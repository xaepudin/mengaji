package com.quran.labs.androidquran.ayahsearch

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LafziPostingsParserTest {

  @Test
  fun `parses typical lafzi posting json into primitive CSR arrays`() {
    val json = """{"24":[60],"185":[67,75],"228":[122,125,130]}"""

    val postings = LafziPostingsParser.parse(json)

    assertThat(postings.size).isEqualTo(3)
    assertThat(postings.ayahIds.toList()).containsExactly(24, 185, 228).inOrder()
    assertThat(postings.positionCount(0)).isEqualTo(1)
    assertThat(postings.positions[postings.posOffsets[0]]).isEqualTo(60)
    assertThat(
      postings.positions.copyOfRange(postings.posOffsets[1], postings.posOffsets[2]).toList()
    ).containsExactly(67, 75).inOrder()
    assertThat(
      postings.positions.copyOfRange(postings.posOffsets[2], postings.posOffsets[3]).toList()
    ).containsExactly(122, 125, 130).inOrder()
  }

  @Test
  fun `handles empty, null, whitespace, and malformed postings gracefully`() {
    assertThat(LafziPostingsParser.parse(null).size).isEqualTo(0)
    assertThat(LafziPostingsParser.parse("").size).isEqualTo(0)
    assertThat(LafziPostingsParser.parse("{}").size).isEqualTo(0)
    assertThat(LafziPostingsParser.parse("not json").size).isEqualTo(0)

    val spaced = LafziPostingsParser.parse("""{ "1" : [ 2 , 9 ] , "42" : [ 100 ] }""")
    assertThat(spaced.size).isEqualTo(2)
    assertThat(spaced.ayahIds.toList()).containsExactly(1, 42).inOrder()
    assertThat(
      spaced.positions.copyOfRange(spaced.posOffsets[0], spaced.posOffsets[1]).toList()
    ).containsExactly(2, 9).inOrder()
  }
}
