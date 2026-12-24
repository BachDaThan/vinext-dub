package com.vinext.dub.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.vinext.dub.core.SpeakerArchetype
import java.util.Locale

/**
 * Wrapper around Android System TTS targeting ViNext Voice.
 * Caches tts.voices once on initialization and prefers voices from a single
 * lightweight engine (e.g. vieneu-nano) for instant <0.2s role switching.
 */
class ViNextTtsEngine(
    context: Context,
    private val onStartSpeaking: () -> Unit,
    private val onDoneSpeaking: () -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var cachedVoices: List<Voice> = emptyList()
    private val roleVoiceMap = mutableMapOf<SpeakerArchetype, Voice>()

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val engine = tts ?: return
        engine.language = Locale("vi", "VN")
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                onStartSpeaking()
            }

            override fun onDone(utteranceId: String?) {
                onDoneSpeaking()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                onDoneSpeaking()
            }
        })

        // Cache voices once and prefer lightweight vieneu-nano voices when present
        val allViVoices = engine.voices.orEmpty().filter {
            it.locale.language.equals("vi", ignoreCase = true)
        }
        val nanoVoices = allViVoices.filter {
            it.name.contains("nano", ignoreCase = true) ||
                it.name.contains("vieneu", ignoreCase = true)
        }
        cachedVoices = if (nanoVoices.isNotEmpty()) nanoVoices else allViVoices
        assignArchetypeVoices(cachedVoices)
        isReady = true
    }

    private fun assignArchetypeVoices(voices: List<Voice>) {
        if (voices.isEmpty()) return
        val archetypes = SpeakerArchetype.values()
        archetypes.forEachIndexed { idx, archetype ->
            roleVoiceMap[archetype] = voices[idx % voices.size]
        }
    }

    fun speak(
        utteranceId: String,
        text: String,
        archetype: SpeakerArchetype,
        speechRate: Float,
        pitch: Float,
        volume: Float
    ) {
        val engine = tts ?: return
        if (!isReady || text.isBlank()) return

        roleVoiceMap[archetype]?.let { voice ->
            engine.voice = voice
        }
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 2.0f))
        engine.setPitch(pitch.coerceIn(0.5f, 1.8f))

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.0f, 1.0f))
        }
        // QUEUE_FLUSH cuts off stale previous lines immediately so speech stays synced with the video
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isReady = false
        roleVoiceMap.clear()
        cachedVoices = emptyList()
    }
}
