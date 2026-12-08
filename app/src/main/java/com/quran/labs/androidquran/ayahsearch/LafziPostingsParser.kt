package com.quran.labs.androidquran.ayahsearch

/**
 * Compact CSR-packed postings for a single Lafzi trigram term.
 *
 * Entry `i` (`0 <= i < size`) corresponds to `ayahId = ayahIds[i]` with positions stored in
 * `positions[posOffsets[i] until posOffsets[i + 1]]`.
 */
internal class TrigramPostings(
  val ayahIds: IntArray,
  val posOffsets: IntArray,
  val positions: IntArray
) {
  val size: Int
    get() = ayahIds.size

  fun positionCount(index: Int): Int = posOffsets[index + 1] - posOffsets[index]

  companion object {
    val EMPTY = TrigramPostings(IntArray(0), IntArray(1), IntArray(0))
  }
}

/**
 * Single-pass streaming scanner for Lafzi's compact posting JSON format:
 * `{"24":[60],"185":[67,75],"228":[122]}`
 *
 * Produces primitive arrays with zero `JSONObject`, `JSONArray`, or boxed `Integer` allocations.
 */
internal object LafziPostingsParser {

  fun parse(json: String?): TrigramPostings {
    if (json.isNullOrEmpty()) return TrigramPostings.EMPTY
    val len = json.length

    // Rough initial capacities based on typical posting density (~10 chars per entry)
    val estEntries = (len / 10).coerceIn(8, 8192)
    var ayahIds = IntArray(estEntries)
    var posOffsets = IntArray(estEntries + 1)
    var positions = IntArray(estEntries * 2)

    var entryCount = 0
    var posCount = 0
    var i = 0

    while (i < len) {
      // Find opening quote of ayahId key
      val quoteStart = json.indexOf('"', i)
      if (quoteStart < 0) break
      val keyStart = quoteStart + 1
      var p = keyStart
      var ayahId = 0
      var hasKeyDigits = false
      var validKey = true
      while (p < len) {
        val c = json[p]
        if (c == '"') break
        val digit = c - '0'
        if (digit in 0..9) {
          ayahId = ayahId * 10 + digit
          hasKeyDigits = true
        } else {
          validKey = false
        }
        p++
      }
      if (p >= len) break
      i = p + 1

      // Find opening '[' of positions array
      val arrayStart = json.indexOf('[', i)
      if (arrayStart < 0) break
      i = arrayStart + 1

      val entryPosStart = posCount
      var currentVal = 0
      var inNumber = false
      var negative = false

      while (i < len) {
        val c = json[i]
        when {
          c in '0'..'9' -> {
            currentVal = currentVal * 10 + (c - '0')
            inNumber = true
          }
          c == '-' && !inNumber -> {
            negative = true
          }
          c == ',' || c == ']' -> {
            if (inNumber && validKey && hasKeyDigits) {
              if (posCount == positions.size) {
                positions = positions.copyOf(positions.size * 2)
              }
              positions[posCount++] = if (negative) -currentVal else currentVal
            }
            currentVal = 0
            inNumber = false
            negative = false
            if (c == ']') {
              i++
              break
            }
          }
        }
        i++
      }

      if (validKey && hasKeyDigits && posCount > entryPosStart) {
        if (entryCount == ayahIds.size) {
          ayahIds = ayahIds.copyOf(ayahIds.size * 2)
          posOffsets = posOffsets.copyOf(ayahIds.size + 1)
        }
        ayahIds[entryCount] = ayahId
        posOffsets[entryCount] = entryPosStart
        entryCount++
      }
    }

    if (entryCount == 0) return TrigramPostings.EMPTY
    posOffsets[entryCount] = posCount
    return TrigramPostings(
      ayahIds = if (entryCount == ayahIds.size) ayahIds else ayahIds.copyOf(entryCount),
      posOffsets = if (entryCount + 1 == posOffsets.size) posOffsets else posOffsets.copyOf(entryCount + 1),
      positions = if (posCount == positions.size) positions else positions.copyOf(posCount)
    )
  }
}
