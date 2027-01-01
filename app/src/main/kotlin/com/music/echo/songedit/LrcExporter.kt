package com.music.echo.songedit

/**
 * LRC export + timing-offset shift over timed lyric lines, adapted from the SimpMusic
 * v2.8.0-v2.9.0 feature specs (GPL-3.0; "Based on SimpMusic by maxrave-dev").
 *
 * RajTune already imports .lrc/.srt/.vtt/.ttml/.txt (LyricsFileReader) and has offset,
 * romanization and translation in the lyrics menu; the missing piece was exporting
 * timed lines back to .lrc. Wiring an export action into SongEditorDialog is held for
 * a follow-up, so nothing calls this yet.
 */
data class TimedLyricLine(
  val startMs: Long,
  val text: String,
)

object LrcExporter {

  /** Shifts every line by [offsetMs], clamping each start at zero. */
  fun shift(lines: List<TimedLyricLine>, offsetMs: Long): List<TimedLyricLine> =
    lines.map { it.copy(startMs = (it.startMs + offsetMs).coerceAtLeast(0L)) }

  /** Renders [lines] sorted by start time as an LRC document with centisecond stamps. */
  fun export(
    lines: List<TimedLyricLine>,
    title: String? = null,
    artist: String? = null,
  ): String = buildString {
    if (!title.isNullOrBlank()) appendLine("[ti:${sanitizeHeader(title)}]")
    if (!artist.isNullOrBlank()) appendLine("[ar:${sanitizeHeader(artist)}]")
    lines.sortedBy { it.startMs }.forEach { line ->
      val totalSec = line.startMs / 1000
      val stamp = "%02d:%02d.%02d".format(totalSec / 60, totalSec % 60, (line.startMs % 1000) / 10)
      appendLine("[$stamp]${sanitizeLineText(line.text)}")
    }
  }

  /**
   * Header values sit inside [ti:...]/[ar:...] tags, so a "]" or a newline in track
   * metadata would close the tag early and corrupt the exported file.
   */
  private fun sanitizeHeader(value: String): String =
    value.replace("]", "").replace("\r", "").replace("\n", " ")

  private fun sanitizeLineText(value: String): String =
    value.replace("\r", "").replace("\n", " ")
}
