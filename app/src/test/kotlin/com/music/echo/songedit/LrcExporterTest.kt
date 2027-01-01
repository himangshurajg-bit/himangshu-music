package com.music.echo.songedit

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcExporterTest {

  @Test
  fun exportSortsLinesAndFormatsStamps() {
    val text =
      LrcExporter.export(
        lines =
          listOf(
            TimedLyricLine(startMs = 65_250, text = "Hello"),
            TimedLyricLine(startMs = 0, text = "Start"),
          ),
        title = "Song",
        artist = "Singer",
      )
    assertEquals(
      "[ti:Song]\n[ar:Singer]\n[00:00.00]Start\n[01:05.25]Hello\n",
      text,
    )
  }

  @Test
  fun exportOmitsBlankHeaders() {
    val text = LrcExporter.export(listOf(TimedLyricLine(1_000, "Line")), title = " ")
    assertEquals("[00:01.00]Line\n", text)
  }

  @Test
  fun exportSanitizesBracketsAndNewlinesInHeadersAndText() {
    val text =
      LrcExporter.export(
        lines = listOf(TimedLyricLine(1_000, "Line\nbreak")),
        title = "Song ]Live",
        artist = "Sin]ger\nName",
      )
    assertEquals("[ti:Song Live]\n[ar:Singer Name]\n[00:01.00]Line break\n", text)
  }

  @Test
  fun shiftMovesLinesAndClampsAtZero() {
    val lines = listOf(TimedLyricLine(3_000, "a"), TimedLyricLine(10_000, "b"))
    assertEquals(listOf(0L, 5_000L), LrcExporter.shift(lines, -5_000).map { it.startMs })
    assertEquals(listOf(3_500L, 10_500L), LrcExporter.shift(lines, 500).map { it.startMs })
  }
}
