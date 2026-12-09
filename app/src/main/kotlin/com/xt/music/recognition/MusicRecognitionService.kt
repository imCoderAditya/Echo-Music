package com.xt.music.recognition

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.music.shazamkit.Shazam
import com.music.shazamkit.models.RecognitionStatus
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import timber.log.Timber

object MusicRecognitionService {

  private const val RECORDING_SAMPLE_RATE = 44100
  private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
  private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

  private const val RECORDING_DURATION_MS = 10000L

  private val _recognitionStatus = MutableStateFlow<RecognitionStatus>(RecognitionStatus.Ready)
  val recognitionStatus: StateFlow<RecognitionStatus> = _recognitionStatus.asStateFlow()

  @Volatile private var activeJob: Job? = null

  fun hasRecordPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
  }

  @SuppressLint("MissingPermission")
  suspend fun recognize(context: Context): RecognitionStatus =
    withContext(Dispatchers.IO) {
      if (!hasRecordPermission(context)) {
        return@withContext RecognitionStatus.Error("Microphone permission not granted")
      }

      activeJob?.cancel()
      activeJob = currentCoroutineContext()[Job]
      _recognitionStatus.value = RecognitionStatus.Listening

      try {
        val audioData = recordAudio()
        var maxAmp = 0
        var i = 0
        while (i + 1 < audioData.size) {
          val sample =
            ((audioData[i].toInt() and 0xFF) or (audioData[i + 1].toInt() shl 8)).toShort()
          val abs = kotlin.math.abs(sample.toInt())
          if (abs > maxAmp) maxAmp = abs
          i += 2
        }
        Timber.d("MusicRecognition recorded ${audioData.size} bytes, maxAmp=$maxAmp")
        if (audioData.isEmpty()) {
          _recognitionStatus.value = RecognitionStatus.Error("No audio captured from microphone")
          return@withContext _recognitionStatus.value
        }

        _recognitionStatus.value = RecognitionStatus.Processing

        val decodedAudio =
          DecodedAudio(
            data = audioData,
            channelCount = 1,
            sampleRate = RECORDING_SAMPLE_RATE,
            pcmEncoding = AUDIO_FORMAT,
          )

        val resampledAudio =
          AudioResampler.resample(decodedAudio, VibraSignature.REQUIRED_SAMPLE_RATE).getOrElse {
            error ->
            _recognitionStatus.value =
              RecognitionStatus.Error("Failed to resample audio: ${error.message}")
            return@withContext _recognitionStatus.value
          }

        require(
          resampledAudio.channelCount == 1 &&
            resampledAudio.sampleRate == VibraSignature.REQUIRED_SAMPLE_RATE &&
            resampledAudio.pcmEncoding == AudioFormat.ENCODING_PCM_16BIT &&
            ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN &&
            resampledAudio.data.isNotEmpty() &&
            resampledAudio.data.size % 2 == 0,
        ) {
          "Invalid audio format for fingerprint generation"
        }

        val signature =
          try {
            VibraSignature.fromI16(resampledAudio.data)
          } catch (e: Exception) {
            _recognitionStatus.value =
              RecognitionStatus.Error("Failed to generate fingerprint: ${e.message}")
            return@withContext _recognitionStatus.value
          }

        val sampleDurationMs =
          (resampledAudio.data.size / 2) * 1000L / VibraSignature.REQUIRED_SAMPLE_RATE

        val result = Shazam.recognize(signature, sampleDurationMs)

        result.fold(
          onSuccess = { recognitionResult ->
            Timber.d("MusicRecognition matched: ${recognitionResult.title} - ${recognitionResult.artist}")
            _recognitionStatus.value = RecognitionStatus.Success(recognitionResult)
          },
          onFailure = { error ->
            Timber.w(error, "MusicRecognition failed")
            val message = error.message ?: "Unknown error"
            _recognitionStatus.value =
              if (message.contains("No match", ignoreCase = true)) {
                RecognitionStatus.NoMatch("No matches found. Try again with clearer audio.")
              } else {
                RecognitionStatus.Error(message)
              }
          },
        )

        _recognitionStatus.value
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.e(e, "MusicRecognition exception")
        _recognitionStatus.value = RecognitionStatus.Error(e.message ?: "Recognition failed")
        _recognitionStatus.value
      } finally {
        if (activeJob === currentCoroutineContext()[Job]) {
          activeJob = null
        }
      }
    }

  @SuppressLint("MissingPermission")
  private suspend fun recordAudio(): ByteArray =
    withContext(Dispatchers.IO) {
      val minBufferSize =
        AudioRecord.getMinBufferSize(RECORDING_SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
      require(minBufferSize > 0) { "Invalid AudioRecord buffer size: $minBufferSize" }
      val bufferSize = minBufferSize * 2

      val audioRecord =
        createAudioRecord(MediaRecorder.AudioSource.UNPROCESSED, bufferSize)
          ?: createAudioRecord(MediaRecorder.AudioSource.MIC, bufferSize)
          ?: throw IllegalStateException("Microphone is unavailable or failed to initialize")

      val outputStream = ByteArrayOutputStream()
      val buffer = ByteArray(bufferSize)
      val startTime = System.currentTimeMillis()

      try {
        audioRecord.startRecording()

        while (System.currentTimeMillis() - startTime < RECORDING_DURATION_MS && isActive) {
          val bytesRead = audioRecord.read(buffer, 0, bufferSize)
          if (bytesRead > 0) {
            outputStream.write(buffer, 0, bytesRead)
          }
        }
      } finally {
        runCatching { audioRecord.stop() }
        audioRecord.release()
      }

      outputStream.toByteArray()
    }

  @SuppressLint("MissingPermission")
  private fun createAudioRecord(audioSource: Int, bufferSize: Int): AudioRecord? {
    val record =
      runCatching {
          AudioRecord(
            audioSource,
            RECORDING_SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            bufferSize,
          )
        }
        .getOrNull() ?: return null
    if (record.state != AudioRecord.STATE_INITIALIZED) {
      record.release()
      return null
    }
    return record
  }

  fun reset() {
    activeJob?.cancel()
    activeJob = null
    _recognitionStatus.value = RecognitionStatus.Ready
  }
}
