package com.quran.labs.androidquran.mutashabihat

import com.quran.data.model.SuraAyah
import kotlin.math.min
import kotlin.math.roundToInt

data class VerseRecord(
  val sura: Int,
  val ayah: Int,
  val text: String
)

data class WordDiffToken(
  val text: String,
  val isDifferent: Boolean
)

data class MutashabihMatch(
  val sura: Int,
  val ayah: Int,
  val text: String,
  val score: Float,
  val similarityPercent: Int,
  val sharedWordCount: Int,
  val longestRun: Int,
  val prefixMatchCount: Int,
  val sourceDiff: List<WordDiffToken>,
  val candidateDiff: List<WordDiffToken>
)

data class MutashabihResult(
  val source: VerseRecord,
  val matches: List<MutashabihMatch>
)

/**
 * Offline Mutashabihat (similar verses) index and word-level diff engine.
 *
 * Indexes all 6,236 Quran verses by normalized Arabic word bigrams so lookups complete in a few
 * milliseconds, then computes an exact word-level LCS alignment to highlight subtle wording
 * differences between verses.
 */
class MutashabihatEngine(verses: List<VerseRecord>) {

  private data class IndexedVerse(
    val record: VerseRecord,
    val rawTokens: List<String>,
    val normalizedTokens: List<String>
  )

  private val byKey: Map<SuraAyah, IndexedVerse>
  private val bigramIndex: Map<String, List<SuraAyah>>
  private val unigramIndex: Map<String, List<SuraAyah>>

  init {
    val map = HashMap<SuraAyah, IndexedVerse>(verses.size * 2)
    val bIndex = HashMap<String, MutableList<SuraAyah>>(48_000)
    val uIndex = HashMap<String, MutableList<SuraAyah>>(20_000)

    for (verse in verses) {
      val key = SuraAyah(verse.sura, verse.ayah)
      val tokens = tokenize(verse.text)
      val raw = tokens.map { it.first }
      val norm = tokens.map { it.second }
      map[key] = IndexedVerse(verse, raw, norm)

      if (norm.size >= 2) {
        val seenBigrams = HashSet<String>(norm.size)
        for (i in 0 until norm.size - 1) {
          val bg = "${norm[i]} ${norm[i + 1]}"
          if (seenBigrams.add(bg)) {
            bIndex.getOrPut(bg) { ArrayList(4) }.add(key)
          }
        }
      }
      if (norm.size <= 3) {
        val seenUni = HashSet<String>(norm.size)
        for (token in norm) {
          if (seenUni.add(token)) {
            uIndex.getOrPut(token) { ArrayList(4) }.add(key)
          }
        }
      }
    }

    byKey = map
    bigramIndex = bIndex
    unigramIndex = uIndex
  }

  fun findSimilar(sura: Int, ayah: Int, limit: Int = 12): MutashabihResult? {
    val sourceKey = SuraAyah(sura, ayah)
    val source = byKey[sourceKey] ?: return null
    val q = source.normalizedTokens
    if (q.isEmpty()) {
      return MutashabihResult(source.record, emptyList())
    }

    val candidateScores = HashMap<SuraAyah, Float>(128)
    if (q.size >= 2) {
      val seen = HashSet<String>(q.size)
      for (i in 0 until q.size - 1) {
        val bg = "${q[i]} ${q[i + 1]}"
        if (!seen.add(bg)) continue
        val postings = bigramIndex[bg] ?: continue
        val weight = if (postings.size <= 200) 1.0f else 0.35f
        for (candKey in postings) {
          if (candKey != sourceKey) {
            candidateScores[candKey] = (candidateScores[candKey] ?: 0f) + weight
          }
        }
      }
    } else {
      val postings = unigramIndex[q[0]].orEmpty()
      for (candKey in postings) {
        if (candKey != sourceKey) {
          candidateScores[candKey] = 1.0f
        }
      }
    }

    if (candidateScores.isEmpty()) {
      return MutashabihResult(source.record, emptyList())
    }

    val topCandidates = candidateScores.entries
      .sortedByDescending { it.value }
      .take(80)

    val matches = ArrayList<MutashabihMatch>()
    val m = q.size
    for ((candKey, _) in topCandidates) {
      val cand = byKey[candKey] ?: continue
      val c = cand.normalizedTokens
      val n = c.size
      if (n == 0) continue

      val (lcs, maxRun) = computeLcsAndMaxRun(q, c)
      val dice = (2f * lcs) / (m + n)
      val coverage = lcs.toFloat() / min(m, n)
      var prefix = 0
      val minLen = min(m, n)
      while (prefix < minLen && q[prefix] == c[prefix]) {
        prefix++
      }

      val passes = if (minLen <= 3) {
        (lcs >= 2 && dice >= 0.50f) || (m == 1 && n == 1 && lcs == 1)
      } else {
        lcs >= 3 && (dice >= 0.30f || maxRun >= 3 || prefix >= 2)
      }
      if (!passes) continue

      val score = 0.50f * dice +
        0.25f * coverage +
        0.15f * min(1f, maxRun / 5f) +
        0.10f * min(1f, prefix / 3f)
      val similarityPercent = if (m == n && lcs == m) {
        100
      } else {
        (dice * 100f).roundToInt().coerceIn(1, 99)
      }

      val (sourceDiff, candidateDiff) = computeWordDiff(
        sourceRaw = source.rawTokens,
        sourceNorm = q,
        candRaw = cand.rawTokens,
        candNorm = c
      )

      matches.add(
        MutashabihMatch(
          sura = cand.record.sura,
          ayah = cand.record.ayah,
          text = cand.record.text,
          score = score,
          similarityPercent = similarityPercent,
          sharedWordCount = lcs,
          longestRun = maxRun,
          prefixMatchCount = prefix,
          sourceDiff = sourceDiff,
          candidateDiff = candidateDiff
        )
      )
    }

    matches.sortWith(
      compareByDescending<MutashabihMatch> { it.score }
        .thenByDescending { it.similarityPercent }
        .thenBy { it.sura }
        .thenBy { it.ayah }
    )
    return MutashabihResult(source.record, matches.take(limit))
  }

  private fun computeLcsAndMaxRun(q: List<String>, c: List<String>): Pair<Int, Int> {
    val n = c.size
    val dp = IntArray(n + 1)
    var prevRun = IntArray(n + 1)
    var curRun = IntArray(n + 1)
    var maxRun = 0

    for (i in q.indices) {
      val qi = q[i]
      var prevDiag = 0
      curRun.fill(0)
      for (j in 0 until n) {
        val saved = dp[j + 1]
        if (qi == c[j]) {
          dp[j + 1] = prevDiag + 1
          val run = prevRun[j] + 1
          curRun[j + 1] = run
          if (run > maxRun) maxRun = run
        } else if (dp[j] > dp[j + 1]) {
          dp[j + 1] = dp[j]
        }
        prevDiag = saved
      }
      val swap = prevRun
      prevRun = curRun
      curRun = swap
    }
    return dp[n] to maxRun
  }

  companion object {
    private val WHITESPACE = Regex("\\s+")

    internal fun normalizeWord(raw: String): String {
      val sb = StringBuilder(raw.length)
      for (ch in raw) {
        val code = ch.code
        // Skip diacritics, tashkeel, waqf marks, tatweel
        if (code in 0x064B..0x065F ||
          code == 0x0670 ||
          code in 0x06D6..0x06ED ||
          code == 0x0640
        ) {
          continue
        }
        val mapped = when (ch) {
          'أ', 'إ', 'آ', 'ٱ' -> 'ا'
          'ى' -> 'ي'
          'ة' -> 'ه'
          'ؤ' -> 'و'
          'ئ' -> 'ي'
          else -> ch
        }
        if (mapped.code in 0x0621..0x064A) {
          sb.append(mapped)
        }
      }
      return sb.toString()
    }

    internal fun tokenize(text: String): List<Pair<String, String>> {
      if (text.isBlank()) return emptyList()
      val parts = text.trim().split(WHITESPACE)
      val out = ArrayList<Pair<String, String>>(parts.size)
      for (part in parts) {
        val norm = normalizeWord(part)
        if (norm.isNotEmpty()) {
          out.add(part to norm)
        }
      }
      return out
    }

    /**
     * Computes exact word-level LCS diff between [sourceNorm] and [candNorm], returning display
     * tokens for both verses with differing words marked `isDifferent = true`.
     */
    internal fun computeWordDiff(
      sourceRaw: List<String>,
      sourceNorm: List<String>,
      candRaw: List<String>,
      candNorm: List<String>
    ): Pair<List<WordDiffToken>, List<WordDiffToken>> {
      val m = sourceNorm.size
      val n = candNorm.size
      val table = Array(m + 1) { IntArray(n + 1) }

      for (i in m - 1 downTo 0) {
        for (j in n - 1 downTo 0) {
          table[i][j] = if (sourceNorm[i] == candNorm[j]) {
            table[i + 1][j + 1] + 1
          } else {
            maxOf(table[i + 1][j], table[i][j + 1])
          }
        }
      }

      val sourceMatched = BooleanArray(m)
      val candMatched = BooleanArray(n)
      var i = 0
      var j = 0
      while (i < m && j < n) {
        if (sourceNorm[i] == candNorm[j]) {
          sourceMatched[i] = true
          candMatched[j] = true
          i++
          j++
        } else if (table[i + 1][j] >= table[i][j + 1]) {
          i++
        } else {
          j++
        }
      }

      val sourceDiff = sourceRaw.mapIndexed { idx, word ->
        WordDiffToken(text = word, isDifferent = !sourceMatched[idx])
      }
      val candDiff = candRaw.mapIndexed { idx, word ->
        WordDiffToken(text = word, isDifferent = !candMatched[idx])
      }
      return sourceDiff to candDiff
    }
  }
}
