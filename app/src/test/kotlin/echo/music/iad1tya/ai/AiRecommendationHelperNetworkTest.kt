package echo.music.iad1tya.ai

import java.io.IOException
import java.net.SocketException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AiRecommendationHelperNetworkTest {

  private val request =
    Request.Builder()
      .url("https://openrouter.ai/api/v1/chat/completions")
      .post("{}".toRequestBody("application/json".toMediaType()))
      .build()

  private fun clientReturning(response: Response): OkHttpClient =
    OkHttpClient.Builder().addInterceptor { response }.build()

  private fun clientThrowing(error: Throwable): OkHttpClient =
    OkHttpClient.Builder()
      .addInterceptor {
        throw error
      }
      .build()

  private fun successResponse(bodyJson: String): Response =
    Response.Builder()
      .request(request)
      .protocol(Protocol.HTTP_1_1)
      .code(200)
      .message("OK")
      .body(bodyJson.toResponseBody("application/json".toMediaType()))
      .build()

  @Test
  fun unknownHostExceptionReturnsNullAndLogsNetworkErrorInsteadOfCrashing() = runBlocking {
    val logs = mutableListOf<String>()
    val result =
      AiRecommendationHelper.executeAiRequest(
        clientThrowing(UnknownHostException("Unable to resolve host \"openrouter.ai\"")),
        request,
      ) {
        logs.add(it)
      }
    assertNull(result)
    assertTrue(logs.any { it.startsWith("Network error:") })
  }

  @Test
  fun ioExceptionReturnsNullAndLogsNetworkError() = runBlocking {
    val logs = mutableListOf<String>()
    val result =
      AiRecommendationHelper.executeAiRequest(
        clientThrowing(SocketException("Connection reset")),
        request,
      ) {
        logs.add(it)
      }
    assertNull(result)
    assertTrue(logs.any { it.startsWith("Network error:") })
  }

  @Test
  fun genericExceptionReturnsNullAndLogsNetworkError() = runBlocking {
    val logs = mutableListOf<String>()
    val result =
      AiRecommendationHelper.executeAiRequest(
        clientThrowing(IOException("SSL failure")),
        request,
      ) {
        logs.add(it)
      }
    assertNull(result)
    assertTrue(logs.any { it.startsWith("Network error:") })
  }

  @Test
  fun cancellationExceptionStillPropagates() = runBlocking {
    try {
      AiRecommendationHelper.executeAiRequest(
        clientThrowing(CancellationException("cancelled")),
        request,
      ) {}
      fail("CancellationException should propagate")
    } catch (e: CancellationException) {
      assertEquals("cancelled", e.message)
    }
  }

  @Test
  fun successfulResponseParsesAiContent() = runBlocking {
    val logs = mutableListOf<String>()
    val body =
      """{"choices":[{"message":{"content":"[{\"title\":\"Song\", \"artist\":\"Artist\"}]"}}]}""".trimIndent()
    val result =
      AiRecommendationHelper.executeAiRequest(
        clientReturning(successResponse(body)),
        request,
      ) {
        logs.add(it)
      }
    assertEquals("[{\"title\":\"Song\", \"artist\":\"Artist\"}]", result)
  }

  @Test
  fun httpErrorReturnsNullAndLogsRequestFailure() = runBlocking {
    val logs = mutableListOf<String>()
    val errorResponse =
      Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(500)
        .message("Server Error")
        .body("error".toResponseBody("text/plain".toMediaType()))
        .build()
    val result =
      AiRecommendationHelper.executeAiRequest(clientReturning(errorResponse), request) {
        logs.add(it)
      }
    assertNull(result)
    assertTrue(logs.any { it.contains("AI Request failed: 500") })
  }
}
