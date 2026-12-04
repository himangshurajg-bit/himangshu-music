package echo.music.iad1tya.betterlyrics

import echo.music.iad1tya.betterlyrics.models.TTMLResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object BetterLyrics {
  private val client by lazy {
    HttpClient(CIO) {
      install(ContentNegotiation) {
        json(
          Json {
            isLenient = true
            ignoreUnknownKeys = true
          },
        )
      }

      install(HttpTimeout) {
        requestTimeoutMillis = 15000
        connectTimeoutMillis = 10000
        socketTimeoutMillis = 15000
      }

      defaultRequest { url("https://lyrics-api.boidu.dev") }

      expectSuccess = false
    }
  }

  private val json = Json {
    isLenient = true
    ignoreUnknownKeys = true
  }

  private fun isTtmlPayload(value: String): Boolean {
    val trimmed = value.trim()
    return trimmed.startsWith("<") &&
      (trimmed.contains("<tt", ignoreCase = true) ||
        trimmed.contains("http://www.w3.org/ns/ttml", ignoreCase = true))
  }

  private suspend fun fetchTTML(
    artist: String,
    title: String,
    duration: Int = -1,
    album: String? = null,
  ): String? = runCatching {
    val response =
      client.get("/getLyrics") {
        parameter("s", title)
        parameter("a", artist)
        if (duration > 0) {
          parameter("d", duration)
        }
        if (!album.isNullOrBlank()) {
          parameter("al", album)
        }
      }
    if (response.status == HttpStatusCode.OK) {
      response.body<TTMLResponse>().ttml
    } else {
      null
    }
  }
    .getOrNull()

  suspend fun getLyrics(
    title: String,
    artist: String,
    duration: Int,
    album: String? = null,
  ) = runCatching {
    // Use exact title and artist - no normalization to ensure correct sync
    // Normalizing can return wrong lyrics (e.g., radio edit vs original)
    val ttml =
      fetchTTML(artist, title, duration, album) ?: throw IllegalStateException("Lyrics unavailable")

    val parsedLines = TTMLParser.parseTTML(ttml)
    if (parsedLines.isEmpty()) {
      throw IllegalStateException("Failed to parse lyrics")
    }

    TTMLParser.toLRC(parsedLines)
  }

  suspend fun getAllLyrics(
    title: String,
    artist: String,
    duration: Int,
    album: String? = null,
    callback: (String) -> Unit,
  ) {
    getLyrics(title, artist, duration, album).onSuccess { lrcString -> callback(lrcString) }
  }

  suspend fun getPortatoLyrics(
    title: String,
    artist: String,
    duration: Int,
    album: String? = null,
  ): Result<String> = runCatching {
    val rawText =
      fetchPortatoRaw(artist, title, duration, album)
        ?: throw IllegalStateException("Portato lyrics unavailable")
    decodePortatoPayload(rawText)?.takeIf { it.isNotBlank() }
      ?: throw IllegalStateException("Portato lyrics unavailable")
  }

  suspend fun getAllPortatoLyrics(
    title: String,
    artist: String,
    duration: Int,
    album: String? = null,
    callback: (String) -> Unit,
  ) {
    getPortatoLyrics(title, artist, duration, album).onSuccess { lrcString -> callback(lrcString) }
  }

  private suspend fun fetchPortatoRaw(
    artist: String,
    title: String,
    duration: Int = -1,
    album: String? = null,
  ): String? = runCatching {
    val response =
      client.get("/qq/getLyrics") {
        parameter("s", title)
        parameter("a", artist)
        if (duration > 0) {
          parameter("d", duration)
        }
        if (!album.isNullOrBlank()) {
          parameter("al", album)
        }
      }
    if (response.status == HttpStatusCode.OK) {
      response.bodyAsText()
    } else {
      null
    }
  }
    .getOrNull()

  private fun decodePortatoPayload(rawText: String): String? {
    val raw = rawText.removePrefix("\uFEFF").trim()
    if (raw.isEmpty()) return null

    val payload = unwrapPortatoContent(raw)

    return when {
      isTtmlPayload(payload) -> {
        val parsedLines = runCatching { TTMLParser.parseTTML(payload) }.getOrNull()
        if (parsedLines.isNullOrEmpty()) null else TTMLParser.toLRC(parsedLines)
      }
      QRCParser.isQrc(payload) -> {
        val parsedLines = QRCParser.parseQrc(payload)
        if (parsedLines.isEmpty()) null else qrcToLrc(parsedLines)
      }
      else -> payload
    }
  }

  private fun unwrapPortatoContent(rawText: String): String {
    val root = runCatching { json.parseToJsonElement(rawText) }.getOrNull() ?: return rawText
    val ttml = (root as? JsonObject)?.get("ttml") as? JsonPrimitive
    return ttml?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: rawText
  }

  private fun qrcToLrc(lines: List<QRCParser.ParsedLine>): String = buildString {
    lines.filter { it.text.isNotBlank() }.forEach { line ->
      appendLine("${lrcTimestamp(line.startTime)}${line.text}")
      if (line.words.size > 1) {
        val wordsData =
          line.words.joinToString("|") { word ->
            "${word.text}:${formatSeconds(word.startTime)}:${formatSeconds(word.endTime)}"
          }
        if (wordsData.isNotEmpty()) appendLine("<$wordsData>")
      }
    }
  }

  private fun formatSeconds(seconds: Double): String =
    String.format(Locale.US, "%.2f", seconds)

  private fun lrcTimestamp(seconds: Double): String {
    val totalCentiseconds = (seconds * 100).toLong().coerceAtLeast(0)
    val minutes = totalCentiseconds / 6000
    val remainingSeconds = (totalCentiseconds % 6000) / 100
    val centiseconds = totalCentiseconds % 100
    return String.format(Locale.US, "[%02d:%02d.%02d]", minutes, remainingSeconds, centiseconds)
  }
}
