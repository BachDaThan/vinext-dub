package com.vinext.dub.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Smart Audio Ducking controller: uses Android AudioFocus (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
 * to duck only the underlying video/media app without touching the device volume slider.
 * Hardware volume buttons control both video and TTS harmoniously.
 */
class AudioDuckingController(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var isDucked = false

    @Synchronized
    fun duck(@Suppress("UNUSED_PARAMETER") keepRatio: Float) {
        if (isDucked) return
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
        isDucked = true
    }

    @Synchronized
    fun restore() {
        if (!isDucked) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        }
        isDucked = false
    }
}
