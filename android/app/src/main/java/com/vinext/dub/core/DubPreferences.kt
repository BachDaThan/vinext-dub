package com.vinext.dub.core

import android.content.Context
import android.content.SharedPreferences

class DubPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var speechRate: Float
        get() = prefs.getFloat(KEY_SPEECH_RATE, 1.0f).coerceIn(0.6f, 2.0f)
        set(value) = prefs.edit().putFloat(KEY_SPEECH_RATE, value.coerceIn(0.6f, 2.0f)).apply()

    /** Ratio of original video volume kept when TTS speaks (0.20–0.25 default). */
    var duckVolumeRatio: Float
        get() = prefs.getFloat(KEY_DUCK_VOLUME, 0.22f).coerceIn(0.05f, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_DUCK_VOLUME, value.coerceIn(0.05f, 1.0f)).apply()

    var dubVolumeRatio: Float
        get() = prefs.getFloat(KEY_DUB_VOLUME, 1.0f).coerceIn(0.2f, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_DUB_VOLUME, value.coerceIn(0.2f, 1.0f)).apply()

    var sourceLanguageCode: String
        get() = prefs.getString(KEY_SOURCE_LANG, "en") ?: "en"
        set(value) = prefs.edit().putString(KEY_SOURCE_LANG, value).apply()

    companion object {
        private const val PREFS_NAME = "vinext_dub_prefs"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_DUCK_VOLUME = "duck_volume_ratio"
        private const val KEY_DUB_VOLUME = "dub_volume_ratio"
        private const val KEY_SOURCE_LANG = "source_lang"
    }
}
