package com.vinext.dub.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import com.vinext.dub.core.PitchEstimator

/**
 * Captures internal playback audio on RAM (Android 10+) via AudioPlaybackCapture
 * and estimates fundamental pitch F0 (Hz) for speaker classification.
 * Releases AudioRecord cleanly when stopped.
 */
class PlaybackPitchMonitor(private val mediaProjection: MediaProjection) {

    private var audioRecord: AudioRecord? = null
    private val sampleRate = 16000
    private val bufferSize = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(2048)

    @Volatile
    var latestF0Hz: Float = 0f
        private set

    @Volatile
    private var running = false
    private var workerThread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        val config = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val record = try {
            AudioRecord.Builder()
                .setAudioPlaybackCaptureConfig(config)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .build()
        } catch (_: Throwable) {
            return
        }

        audioRecord = record
        running = true
        record.startRecording()

        workerThread = Thread({
            val samples = ShortArray(1024)
            while (running) {
                val read = record.read(samples, 0, samples.size)
                if (read > 256) {
                    val slice = if (read == samples.size) samples else samples.copyOf(read)
                    latestF0Hz = PitchEstimator.estimateF0Hz(slice, sampleRate)
                }
            }
        }, "ViNextPitchMonitor").apply {
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    fun release() {
        running = false
        workerThread?.interrupt()
        workerThread = null

        val record = audioRecord
        audioRecord = null
        if (record != null) {
            try {
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    record.stop()
                }
            } catch (_: Throwable) {
            }
            try {
                record.release()
            } catch (_: Throwable) {
            }
        }
        latestF0Hz = 0f
    }
}
