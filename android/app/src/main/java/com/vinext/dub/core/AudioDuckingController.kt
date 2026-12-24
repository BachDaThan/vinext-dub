package com.vinext.dub.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Smart Audio Ducking controller: lowers original video volume while TTS speaks
 * (20–25% ratio via AudioFocus + gentle stream scaling) and restores immediately.
 */
class AudioDuckingController(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var isDucked = false
    private var originalMusicVolume: Int = -1

    @Synchronized
    fun duck(keepRatio: Float) {
        if (isDucked) return
        val ratio = keepRatio.coerceIn(0.05f, 1.0f)
        originalMusicVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val targetVolume = (originalMusicVolume * ratio).toInt().coerceAtLeast(1)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(false)
                .build()
            audioManager.requestAudioFocus(req)
            focusRequest = req
        }

        if (originalMusicVolume > 0 && targetVolume < originalMusicVolume) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
        }
        isDucked = true
    }

    @Synchronized
    fun restore() {
        if (!isDucked) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        }
        if (originalMusicVolume >= 0) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, originalMusicVolume, 0)
            originalMusicVolume = -1
        }
        isDucked = false
    }
}
