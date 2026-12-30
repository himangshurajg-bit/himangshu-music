package echo.music.dsp.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@androidx.annotation.OptIn(UnstableApi::class)
class ModulatedDelayAudioProcessorTest {

  private lateinit var processor: ModulatedDelayAudioProcessor

  @Before
  fun setUp() {
    processor = ModulatedDelayAudioProcessor()
  }

  private fun pcm16(vararg samples: Short): ByteBuffer {
    val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
    samples.forEach { buffer.putShort(it) }
    buffer.flip()
    return buffer
  }

  private fun configure(rate: Int = 8000, channels: Int = 2) {
    processor.configure(AudioProcessor.AudioFormat(rate, channels, C.ENCODING_PCM_16BIT))
  }

  @Test
  fun testConfigurationStereoAndMono() {
    configure()
    assertTrue(processor.isActive)
    configure(channels = 1)
    assertTrue(processor.isActive)
  }

  @Test(expected = AudioProcessor.UnhandledAudioFormatException::class)
  fun testConfigurationThrowsOnUnsupportedChannels() {
    processor.configure(AudioProcessor.AudioFormat(44100, 6, C.ENCODING_PCM_16BIT))
  }

  @Test
  fun testDisabledPassesThroughLosslessly() {
    configure()
    processor.queueInput(pcm16(1000, -500, 2000, 500))
    val out = processor.getOutput()
    assertEquals(1000.toShort(), out.getShort())
    assertEquals((-500).toShort(), out.getShort())
    assertEquals(2000.toShort(), out.getShort())
    assertEquals(500.toShort(), out.getShort())
  }

  @Test
  fun testCrossfeedBlendsChannels() {
    configure()
    processor.config =
      ModulatedDelayConfig(crossfeedEnabled = true, crossfeedAmount = 0.5f)
    processor.queueInput(pcm16(16384, 0))
    val out = processor.getOutput()
    val left = out.getShort().toInt()
    val right = out.getShort().toInt()
    // L: 0.5 * 0.75 + 0 * 0.25 = 0.375 -> ~12288; R: 0 * 0.75 + 0.5 * 0.25 = 0.125 -> ~4096
    assertTrue("left=$left", abs(left - 12288) <= 2)
    assertTrue("right=$right", abs(right - 4096) <= 2)
  }

  @Test
  fun testDelayEchoAppearsAfterDelayTime() {
    configure(rate = 8000)
    processor.config =
      ModulatedDelayConfig(
        delayEnabled = true,
        delayTimeMs = 125,
        delayFeedback = 0f,
        delayMix = 1f,
      )
    val frames = 1001
    val input = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
    input.putShort(16000)
    input.putShort(16000)
    repeat((frames - 1) * 2) { input.putShort(0) }
    input.flip()
    processor.queueInput(input)
    val out = processor.getOutput()
    val samples = ShortArray(frames * 2) { out.getShort() }
    // Frame 0: dry scaled by (1 - mix * 0.4) = 0.6 of 16000.
    assertTrue("frame0=${samples[0]}", abs(samples[0].toInt() - 9600) <= 2)
    // Frame 1: no echo yet.
    assertEquals(0, samples[2].toInt())
    // Frame 1000 (125 ms at 8 kHz): the delayed copy of frame 0.
    assertTrue("echo=${samples[2000]}", samples[2000].toInt() > 10000)
  }

  @Test
  fun testResetDeactivates() {
    configure()
    assertTrue(processor.isActive)
    processor.reset()
    assertFalse(processor.isActive)
  }
}
