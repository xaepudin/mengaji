package com.quran.labs.androidquran.ayahsearch

import android.database.sqlite.SQLiteDatabase
import android.util.LruCache
import kotlin.math.floor
import kotlin.math.min

/**
 * Runs Lafzi searches against the bundled `lafzi.sqlite` database.
 *
 * Optimised for low latency and live debounced typing:
 * - Candidate accumulation runs in a single pass across thresholds (`0.9` -> `0.8` -> `0.7`).
 * - Trigram postings and ayah records are fetched in batched SQLite `IN` queries and cached in
 *   memory via [LruCache].
 * - Postings are parsed via [LafziPostingsParser] directly into primitive [IntArray]s.
 *
 * This class is intentionally synchronous; callers should invoke it off the main thread.
 */
class LafziSearchEngine(private val database: SQLiteDatabase) {

  private val postingsCache = LruCache<String, TrigramPostings>(POSTINGS_CACHE_SIZE)
  private val ayahCache = LruCache<Int, AyahRecord>(AYAH_CACHE_SIZE)

  /**
   * Returns matching ayahs for [query]. Latin queries use Lafzi's phonetic trigram search, while
   * Arabic queries use the bundled FTS table.
   */
  fun search(query: String, isVocal: Boolean): List<AyahSearchResult> {
    val trimmed = normalizePunctuation(query.trim())
    if (trimmed.length < MIN_QUERY_LENGTH) {
      return emptyList()
    }
    return if (isLatinQuery(trimmed)) {
      searchLatin(trimmed, isVocal)
    } else {
      searchArabic(trimmed)
    }
  }

  /**
   * Loads the Arabic text for the given global ayah ids in batched queries while preserving input
   * order. Used by the collection reading screen, which needs text without running a search.
   */
  fun loadAyahTexts(ids: List<Int>): List<AyahText> {
    if (ids.isEmpty()) return emptyList()
    val loaded = loadAyahs(ids)
    val results = ArrayList<AyahText>(ids.size)
    for (id in ids) {
      val ayah = loaded[id] ?: continue
      results += AyahText(ayah.id, ayah.sura, ayah.ayah, ayah.displayText)
    }
    return results
  }

  /**
   * Mobile keyboards often turn straight apostrophes into typographic ones. Lafzi's phonetic
   * encoding treats an apostrophe as hamzah, so normalise the common variants before deciding
   * whether the query is Latin or Arabic.
   */
  private fun normalizePunctuation(query: String): String {
    return query
      .replace('\u2018', '\'')
      .replace('\u2019', '\'')
      .replace('\u201B', '\'')
  }

  private fun isLatinQuery(query: String): Boolean = query.all { it.code < 0x80 }

  // region Latin / phonetic search

  private fun searchLatin(rawQuery: String, isVocal: Boolean): List<AyahSearchResult> {
    val query = LafziQueryNormalizer.normalize(rawQuery, isVocal)
    if (query.length < 3) {
      return emptyList()
    }

    val trigrams = LafziTrigramExtractor.extract(query)
    if (trigrams.isEmpty()) {
      return emptyList()
    }

    // Batch-load all required trigram postings once (using LRU cache for hits)
    val postingsByTerm = loadPostings(trigrams.keys, isVocal)
    if (postingsByTerm.isEmpty()) {
      return emptyList()
    }

    // Single-pass candidate accumulation across all trigrams
    val documents = HashMap<Int, MatchedDocument>(256)
    for ((term, trigram) in trigrams) {
      val postings = postingsByTerm[term] ?: continue
      val entryCount = postings.size
      val ayahIds = postings.ayahIds
      val offsets = postings.posOffsets
      val allPositions = postings.positions
      for (i in 0 until entryCount) {
        val ayahId = ayahIds[i]
        val start = offsets[i]
        val end = offsets[i + 1]
        val count = end - start

        val document = documents[ayahId]
        if (document == null) {
          val created = MatchedDocument(ayahId = ayahId, matchedTrigramsCount = 1)
          created.appendPositions(allPositions, start, end)
          documents[ayahId] = created
        } else {
          // A repeated trigram in the query should not count more often than it occurs in the
          // ayah. This mirrors Lafzi's `min(query frequency, ayah frequency)` rule.
          document.matchedTrigramsCount += min(trigram.frequency, count)
          document.appendPositions(allPositions, start, end)
        }
      }
    }

    if (documents.isEmpty()) {
      return emptyList()
    }

    // Evaluate thresholds 0.9 -> 0.8 -> 0.7 in memory against the already-accumulated candidates
    val maxScore = query.length - 2
    var filtered: List<MatchedDocument> = emptyList()
    for (tenths in 9 downTo 7) {
      val minScore = (tenths / 10.0) * maxScore
      val candidates = ArrayList<MatchedDocument>()
      for (document in documents.values) {
        if (document.matchedTrigramsCount >= minScore) {
          candidates += document
        }
      }
      if (candidates.isNotEmpty()) {
        filtered = candidates
        break
      }
    }
    if (filtered.isEmpty()) {
      return emptyList()
    }

    for (document in filtered) {
      val lis = LafziScoring.longestContiguousSubsequenceInPlace(
        document.positionsBuffer,
        document.positionsSize,
        MAX_GAP
      )
      document.lis = lis
      document.score = lis.size * LafziScoring.reciprocalDiffAverage(lis)
    }

    // Batch-load all matching ayahs in a single query (with cache hits reused)
    val ayahMap = loadAyahs(filtered.map { it.ayahId })
    val results = ArrayList<RankedResult>(filtered.size)
    for (document in filtered) {
      val ayah = ayahMap[document.ayahId] ?: continue
      val mappingPositions = if (isVocal) ayah.vocalMapping else ayah.nonVocalMapping
      val computedRanges = highlightLatinMatch(document.lis, mappingPositions)
      document.score += wordBoundaryBonus(ayah.text, computedRanges)
      // Muqathaat ayahs display a shorter Uthmani form than the text the positions refer to.
      val highlightRanges = if (ayah.canHighlight) computedRanges else emptyList()
      val relevance = if (maxScore > 0) {
        min(floor(document.score / maxScore * 100).toInt(), 100)
      } else {
        0
      }
      results += RankedResult(document.ayahId, document.score, ayah, highlightRanges, relevance)
    }

    results.sortWith(
      compareByDescending<RankedResult> { it.score }.thenBy { it.ayahId }
    )
    return results.map { it.toSearchResult() }
  }

  private fun loadPostings(terms: Set<String>, isVocal: Boolean): Map<String, TrigramPostings> {
    val result = HashMap<String, TrigramPostings>(terms.size * 2)
    val prefix = if (isVocal) "v:" else "n:"
    val missing = ArrayList<String>()

    for (term in terms) {
      val cached = postingsCache.get(prefix + term)
      if (cached != null) {
        if (cached.size > 0) {
          result[term] = cached
        }
      } else {
        missing += term
      }
    }

    if (missing.isEmpty()) return result

    val table = if (isVocal) VOCAL_INDEX_TABLE else NON_VOCAL_INDEX_TABLE
    var offset = 0
    while (offset < missing.size) {
      val end = min(offset + SQL_BATCH_SIZE, missing.size)
      val batchSize = end - offset
      val placeholders = buildPlaceholders(batchSize)
      val args = Array(batchSize) { missing[offset + it] }
      val foundInBatch = HashSet<String>(batchSize * 2)

      database.rawQuery(
        "SELECT $COL_TERM, $COL_POST FROM $table WHERE $COL_TERM IN ($placeholders)",
        args
      ).use { cursor ->
        while (cursor.moveToNext()) {
          val term = cursor.getString(0) ?: continue
          val parsed = LafziPostingsParser.parse(cursor.getString(1))
          postingsCache.put(prefix + term, parsed)
          foundInBatch += term
          if (parsed.size > 0) {
            result[term] = parsed
          }
        }
      }

      // Cache negative lookups too so repeated typing doesn't re-query nonexistent trigrams
      for (i in offset until end) {
        val term = missing[i]
        if (term !in foundInBatch) {
          postingsCache.put(prefix + term, TrigramPostings.EMPTY)
        }
      }
      offset = end
    }

    return result
  }

  private fun highlightLatinMatch(
    lis: IntArray,
    mappingPositions: IntArray
  ): List<IntRange> {
    if (lis.isEmpty() || mappingPositions.isEmpty()) {
      return emptyList()
    }

    // Each matched trigram covers three phonetic characters (position, position+1, position+2).
    // Since `lis` is already sorted ascending, we can deduplicate phonetic positions linearly
    // without allocating a HashSet or boxing ints.
    val mappingSize = mappingPositions.size
    val realPositions = IntArray(lis.size * 3)
    var realCount = 0
    var lastPhonetic = Int.MIN_VALUE

    for (i in lis.indices) {
      val base = lis[i]
      for (delta in 0..2) {
        val phoneticPos = base + delta
        if (phoneticPos > lastPhonetic) {
          lastPhonetic = phoneticPos
          val mappingIndex = phoneticPos - 1
          if (mappingIndex in 0 until mappingSize) {
            realPositions[realCount++] = mappingPositions[mappingIndex]
          }
        }
      }
    }

    if (realCount == 0) return emptyList()
    return LafziScoring.longestHighlightLookforwardInPlace(
      realPositions,
      realCount,
      HIGHLIGHT_LOOK_AHEAD
    )
  }

  // endregion

  // region Arabic FTS search

  private fun searchArabic(rawQuery: String): List<AyahSearchResult> {
    val matchQuery = buildArabicMatchQuery(rawQuery)
    if (matchQuery.isEmpty()) {
      return emptyList()
    }

    val matches = ArrayList<ArabicMatch>()
    database.rawQuery(ARABIC_SEARCH_SQL, arrayOf(matchQuery)).use { cursor ->
      while (cursor.moveToNext()) {
        val ayahId = cursor.getInt(0)
        val offsets = cursor.getString(1)
        val fullLength = cursor.getInt(2)
        val shortLength = cursor.getInt(3)
        val matchInfo = cursor.getBlob(4)
        val score = if (matchInfo != null && matchInfo.isNotEmpty()) {
          matchInfo[0].toInt() and 0xFF
        } else {
          0
        }
        matches += ArabicMatch(
          ayahId = ayahId,
          score = score,
          positions = parseOffsets(offsets, fullLength, shortLength)
        )
      }
    }

    if (matches.isEmpty()) return emptyList()

    matches.sortWith(compareByDescending<ArabicMatch> { it.score }.thenBy { it.ayahId })
    val ayahMap = loadAyahs(matches.map { it.ayahId })
    return matches.mapNotNull { match ->
      val ayah = ayahMap[match.ayahId] ?: return@mapNotNull null
      AyahSearchResult(
        ayahId = ayah.id,
        sura = ayah.sura,
        ayah = ayah.ayah,
        arabicText = ayah.displayText,
        highlightRanges = if (ayah.canHighlight) {
          LafziScoring.longestHighlightLookforward(match.positions, HIGHLIGHT_LOOK_AHEAD)
        } else {
          emptyList()
        },
        relevance = 0
      )
    }
  }

  /**
   * Lafzi stores the reversed ayah text in its FTS index, so it prefixes every search term with `*`
   * and reverses the whole query before matching.
   */
  private fun buildArabicMatchQuery(query: String): String {
    val terms = query.split(' ')
      .filter { it.length > LAZY_ARABIC_MIN_TERM_LENGTH }
    if (terms.isEmpty()) {
      return ""
    }
    return terms.joinToString(" ") { "*$it" }.reversed()
  }

  /**
   * Decodes the space separated output of FTS4 `offsets()` into character positions.
   *
   * Port of Lafzi's `QuranText.splitOffsets`. The calculations compensate for the difference in
   * length between the fully vocalised ayah and the shorter text that was indexed.
   */
  private fun parseOffsets(
    offsets: String?,
    fullLength: Int,
    shortLength: Int
  ): List<Int> {
    if (offsets.isNullOrBlank() || shortLength <= 0) {
      return emptyList()
    }

    val parts = offsets.split(' ')
    val positions = ArrayList<Int>()
    var biggestMinus = 0
    var index = 0
    while (index + 3 < parts.size) {
      val offset = parts[index + 2].toIntOrNull() ?: break
      val size = parts[index + 3].toIntOrNull() ?: break
      val adjusted =
        (shortLength - offset - size * (fullLength.toDouble() / shortLength)).toInt()
      if (adjusted < biggestMinus) {
        biggestMinus = adjusted
      }
      for (position in 0 until size) {
        positions += adjusted + position
      }
      index += 4
    }

    if (biggestMinus < 0) {
      for (position in positions.indices) {
        positions[position] -= biggestMinus
      }
    }
    return LafziScoring.longestContiguousSubsequence(positions, MAX_GAP)
  }

  // endregion

  private fun loadAyahs(ids: List<Int>): Map<Int, AyahRecord> {
    if (ids.isEmpty()) return emptyMap()
    val result = HashMap<Int, AyahRecord>(ids.size * 2)
    val missing = ArrayList<Int>()
    val seenMissing = HashSet<Int>()

    for (id in ids) {
      val cached = ayahCache.get(id)
      if (cached != null) {
        result[id] = cached
      } else if (seenMissing.add(id)) {
        missing += id
      }
    }

    if (missing.isEmpty()) return result

    var offset = 0
    while (offset < missing.size) {
      val end = min(offset + SQL_BATCH_SIZE, missing.size)
      val idList = StringBuilder((end - offset) * 5)
      for (i in offset until end) {
        if (i > offset) idList.append(',')
        idList.append(missing[i])
      }
      val sql =
        "SELECT $COL_ID, $COL_SURA, $COL_AYAH, $COL_ARABIC, $COL_MUQATHAAT, " +
          "$VOCAL_MAPPING_COLUMN, $NON_VOCAL_MAPPING_COLUMN " +
          "FROM $AYAH_TABLE WHERE $COL_ID IN ($idList)"
      database.rawQuery(sql, null).use { cursor ->
        while (cursor.moveToNext()) {
          val id = cursor.getInt(0)
          val record = AyahRecord(
            id = id,
            sura = cursor.getInt(1),
            ayah = cursor.getInt(2),
            text = cursor.getString(3).orEmpty(),
            muqathaat = cursor.getString(4),
            vocalMappingRaw = cursor.getString(5),
            nonVocalMappingRaw = cursor.getString(6)
          )
          ayahCache.put(id, record)
          result[id] = record
        }
      }
      offset = end
    }

    return result
  }

  /**
   * Lafzi gives a tiny bonus when the match ends on a word boundary. It only breaks ties, but it
   * is part of the result ordering users see in Lafzi.
   */
  private fun wordBoundaryBonus(text: String, ranges: List<IntRange>): Double {
    val lastEnd = ranges.lastOrNull()?.last ?: return 0.0
    var endPosition = lastEnd
    if (endPosition > text.length - 3) {
      endPosition = text.length - 3
    }
    if (endPosition < 0) {
      return 0.0
    }

    return if (text.length - 1 <= endPosition + 1 || text.getOrNull(endPosition + 1) == ' ') {
      WORD_BOUNDARY_BONUS
    } else if (text.length - 1 <= endPosition + 2 || text.getOrNull(endPosition + 2) == ' ') {
      WORD_BOUNDARY_BONUS
    } else if (text.length - 1 <= endPosition + 3 || text.getOrNull(endPosition + 3) == ' ') {
      WORD_BOUNDARY_BONUS
    } else {
      0.0
    }
  }

  private fun buildPlaceholders(count: Int): String {
    val sb = StringBuilder(count * 2)
    for (i in 0 until count) {
      if (i > 0) sb.append(',')
      sb.append('?')
    }
    return sb.toString()
  }

  private class AyahRecord(
    val id: Int,
    val sura: Int,
    val ayah: Int,
    val text: String,
    val muqathaat: String?,
    private val vocalMappingRaw: String?,
    private val nonVocalMappingRaw: String?
  ) {
    val displayText: String
      get() = if (muqathaat.isNullOrEmpty()) text else muqathaat

    /**
     * Highlight positions are relative to [text]. Muqathaat ayahs display a different, shorter
     * Uthmani form, so highlighting their displayed text would be misleading.
     */
    val canHighlight: Boolean
      get() = displayText == text

    val vocalMapping: IntArray by lazy { parsePositionIntArray(vocalMappingRaw) }
    val nonVocalMapping: IntArray by lazy { parsePositionIntArray(nonVocalMappingRaw) }
  }

  private class MatchedDocument(
    val ayahId: Int,
    var matchedTrigramsCount: Int
  ) {
    var positionsBuffer = IntArray(8)
    var positionsSize = 0
    var lis: IntArray = IntArray(0)
    var score: Double = 0.0

    fun appendPositions(source: IntArray, start: Int, end: Int) {
      val count = end - start
      if (count <= 0) return
      val needed = positionsSize + count
      if (needed > positionsBuffer.size) {
        var nextCap = positionsBuffer.size * 2
        while (nextCap < needed) nextCap *= 2
        positionsBuffer = positionsBuffer.copyOf(nextCap)
      }
      System.arraycopy(source, start, positionsBuffer, positionsSize, count)
      positionsSize = needed
    }
  }

  private data class ArabicMatch(
    val ayahId: Int,
    val score: Int,
    val positions: List<Int>
  )

  private data class RankedResult(
    val ayahId: Int,
    val score: Double,
    val ayah: AyahRecord,
    val highlightRanges: List<IntRange>,
    val relevance: Int
  ) {
    fun toSearchResult(): AyahSearchResult = AyahSearchResult(
      ayahId = ayahId,
      sura = ayah.sura,
      ayah = ayah.ayah,
      arabicText = ayah.displayText,
      highlightRanges = highlightRanges,
      relevance = relevance
    )
  }

  private companion object {
    const val MIN_QUERY_LENGTH = 3
    const val MAX_GAP = 7
    const val HIGHLIGHT_LOOK_AHEAD = 6
    const val LAZY_ARABIC_MIN_TERM_LENGTH = 2
    const val WORD_BOUNDARY_BONUS = 0.001

    const val SQL_BATCH_SIZE = 500
    const val POSTINGS_CACHE_SIZE = 256
    const val AYAH_CACHE_SIZE = 512

    const val AYAH_TABLE = "ayat_quran"
    const val COL_ID = "_id"
    const val COL_SURA = "surah_no"
    const val COL_AYAH = "ayat_no"
    const val COL_ARABIC = "ayat_arabic"
    const val COL_MUQATHAAT = "ayat_muqathaat"
    const val VOCAL_MAPPING_COLUMN = "vocal_mapping_position"
    const val NON_VOCAL_MAPPING_COLUMN = "nonvocal_mapping_position"

    const val VOCAL_INDEX_TABLE = "vocal_index"
    const val NON_VOCAL_INDEX_TABLE = "nonvocal_index"
    const val COL_TERM = "term"
    const val COL_POST = "post"

    const val ARABIC_SEARCH_SQL = """
      SELECT
        docid,
        offsets(quran_text) AS pos,
        ayat_quran.arabic_text_length AS full_length,
        ayat_quran.short_arabic_text_length AS short_length,
        matchinfo(quran_text, 's') AS subsequence
      FROM quran_text
      JOIN ayat_quran ON ayat_quran._id = quran_text.docid
      WHERE text_reverse MATCH ?
    """

    fun parsePositionIntArray(raw: String?): IntArray {
      if (raw.isNullOrEmpty()) return IntArray(0)
      var count = 1
      for (i in raw.indices) {
        if (raw[i] == ',') count++
      }
      val out = IntArray(count)
      var outIdx = 0
      var value = 0
      var hasDigits = false
      for (i in raw.indices) {
        val c = raw[i]
        if (c in '0'..'9') {
          value = value * 10 + (c - '0')
          hasDigits = true
        } else if (c == ',') {
          if (hasDigits) {
            out[outIdx++] = value
            value = 0
            hasDigits = false
          }
        }
      }
      if (hasDigits) {
        out[outIdx++] = value
      }
      return if (outIdx == out.size) out else out.copyOf(outIdx)
    }
  }
}
