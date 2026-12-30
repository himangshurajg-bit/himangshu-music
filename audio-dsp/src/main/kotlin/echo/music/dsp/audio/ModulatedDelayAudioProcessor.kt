package echo.music.dsp.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Feature-gap port adapted from the SimpMusic v2.8.0-v2.9.0 feature specs (GPL-3.0).
 * RajTune is distributed under GPL-3.0; see LICENSE and HIMANGSHU_FORK_NOTICES.md
 * ("Based on SimpMusic by maxrave-dev"). This processor reimplements the spec; it is
 * not copied SimpMusic source.
 *
 * Delay, chorus/flanger and crossfeed for the player DSP chain. RajTune already ships
 * EQ, ducking, stereo widening and reverb/8D through DspController; those are not
 * duplicated here. Disabled by default: passthrough until a config enables an effect.
 * Chorus and flanger share one modulated tap (flanger wins when both are on).
 * Crossfeed is stereo-only; mono gets delay/modulation on its single channel.
 */
data class ModulatedDelayConfig(
  val delayEnabled: Boolean = false,
  val delayTimeMs: Int = 400,
  val delayFeedback: Float = 0.45f,
  val delayMix: Float = 0.30f,
  val chorusEnabled: Boolean = false,
  val chorusDepthMs: Float = 3.5f,
  val chorusRateHz: Float = 0.8f,
  val chorusMix: Float = 0.28f,
  val flangerEnabled: Boolean = false,
  val flangerRateHz: Float = 0.35f,
  val flangerFeedback: Float = 0.5f,
  val flangerMix: Float = 0.30f,
  val crossfeedEnabled: Boolean = false,
  val crossfeedAmount: Float = 0.35f,
) {
  val anyEnabled: Boolean
    get() = delayEnabled || chorusEnabled || flangerEnabled || crossfeedEnabled

  companion object {
    val Off = ModulatedDelayConfig()
    val Slapback =
      ModulatedDelayConfig(delayEnabled = true, delayTimeMs = 120, delayFeedback = 0.25f, delayMix = 0.28f)
    val DubDelay =
      ModulatedDelayConfig(delayEnabled = true, delayTimeMs = 650, delayFeedback = 0.72f, delayMix = 0.42f)
    val Chorus = ModulatedDelayConfig(chorusEnabled = true)
    val Flanger = ModulatedDelayConfig(flangerEnabled = true)
  }
}

@UnstableApi
class ModulatedDelayAudioProcessor : AudioProcessor {

  @Volatile var config: ModulatedDelayConfig = ModulatedDelayConfig.Off

  private var sampleRateHz = 0
  private var channelCount = 0
  private var encoding = C.ENCODING_INVALID
  private var configured = false
  private var delayBufL = FloatArray(0)
  private var delayBufR = FloatArray(0)
  private var delayWriteIdx = 0
  private var modBufL = FloatArray(0)
  private var modBufR = FloatArray(0)
  private var modWriteIdx = 0
  private var lfoPhase = 0.0
  private var outputBuffer: ByteBuffer = EMPTY_BUFFER
  private var inputEnded = false

  companion object {
    private val EMPTY_BUFFER: ByteBuffer =
      ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
  }

  override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
    if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
      throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
    }
    sampleRateHz = inputAudioFormat.sampleRate
    channelCount = inputAudioFormat.channelCount
    encoding = inputAudioFormat.encoding
    delayBufL = FloatArray((sampleRateHz * 2.1).toInt().coerceAtLeast(2))
    delayBufR = FloatArray(delayBufL.size)
    modBufL = FloatArray((sampleRateHz * 0.05).toInt().coerceAtLeast(2))
    modBufR = FloatArray(modBufL.size)
    clearState()
    configured = true
    return inputAudioFormat
  }

  // Stays in the chain once configured (mirroring StereoWidenerAudioProcessor);
  // queueInput passes audio through unchanged while every effect is disabled.
  override fun isActive(): Boolean = configured

  override fun queueInput(inputBuffer: ByteBuffer) {
    val inputSize = inputBuffer.remaining()
    if (inputSize == 0) return
    if (outputBuffer.capacity() < inputSize) {
      outputBuffer = ByteBuffer.allocateDirect(inputSize).order(ByteOrder.nativeOrder())
    } else {
      outputBuffer.clear()
    }
    val cfg = config
    if (!cfg.anyEnabled || !configured || sampleRateHz <= 0) {
      repeat(inputSize / 2) { outputBuffer.putShort(inputBuffer.getShort()) }
      outputBuffer.flip()
      return
    }
    val stereo = channelCount == 2
    val delaySamples =
      ((cfg.delayTimeMs.coerceIn(20, 2000) / 1000f) * sampleRateHz)
        .toInt()
        .coerceIn(1, (delayBufL.size - 1).coerceAtLeast(1))
    val delayFb = cfg.delayFeedback.coerceIn(0f, 0.90f)
    val delayMix = cfg.delayMix.coerceIn(0f, 1f)
    val crossfeed = cfg.crossfeedAmount.coerceIn(0f, 0.7f)
    val useMod = cfg.chorusEnabled || cfg.flangerEnabled
    val modRate = if (cfg.flangerEnabled) cfg.flangerRateHz else cfg.chorusRateHz
    val baseMs = if (cfg.flangerEnabled) 2.5f else 18f
    val depthMs = if (cfg.flangerEnabled) 1.8f else cfg.chorusDepthMs
    val modMix = if (cfg.flangerEnabled) cfg.flangerMix else cfg.chorusMix
    val modFb = if (cfg.flangerEnabled) cfg.flangerFeedback.coerceIn(0f, 0.8f) else 0f
    val frames = inputSize / (2 * channelCount)
    repeat(frames) {
      var left = inputBuffer.getShort() / 32768f
      var right = if (stereo) inputBuffer.getShort() / 32768f else left
      if (cfg.crossfeedEnabled && stereo) {
        val dryL = left
        val dryR = right
        left = dryL * (1f - crossfeed * 0.5f) + dryR * (crossfeed * 0.5f)
        right = dryR * (1f - crossfeed * 0.5f) + dryL * (crossfeed * 0.5f)
      }
      if (useMod && modBufL.isNotEmpty()) {
        val lfo = sin(lfoPhase)
        lfoPhase += (2.0 * PI * modRate) / sampleRateHz
        if (lfoPhase >= 2.0 * PI) lfoPhase -= 2.0 * PI
        val offset =
          (((baseMs + lfo.toFloat() * depthMs) / 1000f) * sampleRateHz)
            .toInt()
            .coerceIn(1, (modBufL.size - 1).coerceAtLeast(1))
        val readIdx = (modWriteIdx - offset + modBufL.size) % modBufL.size
        val wetL = modBufL[readIdx]
        val wetR = if (stereo) modBufR[readIdx] else wetL
        modBufL[modWriteIdx] = (left + wetL * modFb).coerceIn(-1f, 1f)
        if (stereo) modBufR[modWriteIdx] = (right + wetR * modFb).coerceIn(-1f, 1f)
        modWriteIdx = (modWriteIdx + 1) % modBufL.size
        left = left * (1f - modMix * 0.5f) + wetL * modMix
        right = right * (1f - modMix * 0.5f) + wetR * modMix
      }
      if (cfg.delayEnabled && delayBufL.isNotEmpty()) {
        val readIdx = (delayWriteIdx - delaySamples + delayBufL.size) % delayBufL.size
        val dL = delayBufL[readIdx]
        val dR = if (stereo) delayBufR[readIdx] else dL
        delayBufL[delayWriteIdx] = (left + dL * delayFb).coerceIn(-1f, 1f)
        if (stereo) delayBufR[delayWriteIdx] = (right + dR * delayFb).coerceIn(-1f, 1f)
        delayWriteIdx = (delayWriteIdx + 1) % delayBufL.size
        left = left * (1f - delayMix * 0.4f) + dL * delayMix
        right = right * (1f - delayMix * 0.4f) + dR * delayMix
      }
      outputBuffer.putShort((left.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort())
      if (stereo) {
        outputBuffer.putShort((right.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort())
      }
    }
    outputBuffer.flip()
  }

  override fun getOutput(): ByteBuffer {
    val buffer = outputBuffer
    outputBuffer = EMPTY_BUFFER
    return buffer
  }

  override fun isEnded(): Boolean = inputEnded && outputBuffer.remaining() == 0

  @Deprecated("Deprecated in Java")
  override fun flush() {
    outputBuffer = EMPTY_BUFFER
    inputEnded = false
    clearState()
  }

  override fun reset() {
    @Suppress("DEPRECATION") flush()
    channelCount = 0
    sampleRateHz = 0
    encoding = C.ENCODING_INVALID
    configured = false
  }

  override fun queueEndOfStream() {
    inputEnded = true
  }

  private fun clearState() {
    delayBufL.fill(0f)
    delayBufR.fill(0f)
    modBufL.fill(0f)
    modBufR.fill(0f)
    delayWriteIdx = 0
    modWriteIdx = 0
    lfoPhase = 0.0
  }
}
