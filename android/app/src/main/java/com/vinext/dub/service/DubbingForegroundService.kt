package com.vinext.dub.service

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.vinext.dub.R
import com.vinext.dub.ViNextDubApp
import com.vinext.dub.audio.PlaybackPitchMonitor
import com.vinext.dub.core.AudioDuckingController
import com.vinext.dub.core.DubPreferences
import com.vinext.dub.core.DubState
import com.vinext.dub.core.FrameDiff
import com.vinext.dub.core.SpeakerArchetype
import com.vinext.dub.core.SpeakerMatcher
import com.vinext.dub.core.SpeechQueueManager
import com.vinext.dub.core.SubtitleRole
import com.vinext.dub.core.SubtitleSplitter
import com.vinext.dub.core.TtsEmotionStylist
import com.vinext.dub.ocr.ScreenCaptureController
import com.vinext.dub.ocr.SubtitleDetector
import com.vinext.dub.translate.SubtitleTranslator
import com.vinext.dub.tts.ViNextTtsEngine
import com.vinext.dub.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DubbingForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var scanJob: Job? = null

    private lateinit var prefs: DubPreferences
    private lateinit var duckingController: AudioDuckingController
    private lateinit var ttsEngine: ViNextTtsEngine

    private var mediaProjection: MediaProjection? = null
    private var captureController: ScreenCaptureController? = null
    private var pitchMonitor: PlaybackPitchMonitor? = null

    private val frameDiff = FrameDiff()
    private val detector = SubtitleDetector()
    private val translator = SubtitleTranslator()
    private val speakerMatcher = SpeakerMatcher()
    private val speechQueue = SpeechQueueManager()

    private var lastSubtitleText = ""
    private var captureIntervalMs = 280L
    private var isBatteryReceiverRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
            val tempC = tempTenths / 10f
            // Thermal throttling: >= 39°C -> 500ms, recover < 37°C -> 280ms
            if (tempC >= 39f) {
                captureIntervalMs = 500L
            } else if (tempC < 37f) {
                captureIntervalMs = 280L
            }
            DubState.update {
                it.copy(
                    batteryTempCelsius = tempC,
                    captureIntervalMs = captureIntervalMs
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = DubPreferences(this)
        duckingController = AudioDuckingController(this)
        ttsEngine = ViNextTtsEngine(
            context = this,
            onStartSpeaking = {
                duckingController.duck(prefs.duckVolumeRatio)
            },
            onDoneSpeaking = {
                duckingController.restore()
            }
        )
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        isBatteryReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                if (resultCode == Activity.RESULT_OK && data != null) {
                    val fgsType = when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                        else -> 0
                    }
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)
                    startPipeline(resultCode, data)
                } else {
                    stopSelf()
                }
            }

            ACTION_TOGGLE_SCAN -> {
                val wasActive = DubState.state.value.isScanningActive
                val newActive = !wasActive
                DubState.update { it.copy(isScanningActive = newActive) }
                if (!newActive) {
                    ttsEngine.stop()
                    speechQueue.clear()
                    duckingController.restore()
                } else {
                    // Reset dedupe state so resuming immediately reads the current subtitle
                    lastSubtitleText = ""
                    frameDiff.reset()
                }
            }

            ACTION_STOP -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startPipeline(resultCode: Int, data: Intent) {
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = mpm.getMediaProjection(resultCode, data) ?: run {
            stopSelf()
            return
        }
        mediaProjection = projection

        val capture = ScreenCaptureController(this, projection)
        try {
            capture.start(onProjectionStopped = { stopSelf() })
            captureController = capture
        } catch (e: Throwable) {
            capture.release()
            throw e
        }

        // AudioPlaybackCapture is optional on some OEM ROMs; never crash the whole service if blocked
        try {
            val monitor = PlaybackPitchMonitor(projection)
            monitor.start()
            pitchMonitor = monitor
        } catch (_: Throwable) {
            pitchMonitor = null
        }

        DubState.update {
            it.copy(
                isServiceRunning = true,
                isScanningActive = false
            )
        }

        // Launch floating bubble overlay
        startService(Intent(this, FloatingOverlayService::class.java))

        scanJob?.cancel()
        scanJob = scope.launch {
            while (isActive) {
                if (DubState.state.value.isScanningActive) {
                    processOneFrame()
                }
                delay(captureIntervalMs)
            }
        }
    }

    private suspend fun processOneFrame() {
        val framePair = captureController?.captureFrame() ?: return
        val (bitmap, sample) = framePair
        try {
            if (!frameDiff.hasSignificantChange(sample)) return

            val nowMs = System.currentTimeMillis()
            val blocks = detector.detect(bitmap, prefs.sourceLanguageCode, nowMs)
            if (blocks.isEmpty()) return

            val f0Hz = pitchMonitor?.latestF0Hz ?: 0f

            for (block in blocks) {
                val rawText = block.text.trim()
                if (rawText.isEmpty() || rawText == lastSubtitleText) continue

                if (speakerMatcher.isMusicSubtitle(rawText)) {
                    ttsEngine.stop()
                    speechQueue.clear()
                    duckingController.restore()
                    lastSubtitleText = rawText
                    continue
                }

                lastSubtitleText = rawText
                val splitLines = SubtitleSplitter.splitLines(rawText)
                val isOverlap = splitLines.size > 1
                val archetypes = speakerMatcher.assignDistinctForOverlap(splitLines.size, f0Hz)

                splitLines.forEachIndexed { idx, line ->
                    val translated = if (prefs.sourceLanguageCode.equals("vi", ignoreCase = true)) {
                        line
                    } else {
                        translator.translateOffline(line, prefs.sourceLanguageCode)
                    }
                    if (translated.isBlank()) return@forEachIndexed

                    val role = block.role
                    val archetype = if (role == SubtitleRole.NARRATOR_CAPTION) {
                        SpeakerArchetype.NARRATOR
                    } else {
                        archetypes.getOrElse(idx) {
                            speakerMatcher.assignVoiceForSpeaker("spk_$idx", f0Hz)
                        }
                    }

                    speechQueue.enqueue(
                        text = translated,
                        role = role,
                        archetype = archetype,
                        nowMs = System.currentTimeMillis(),
                        isOverlap = isOverlap
                    )

                    DubState.update {
                        it.copy(
                            lastDetectedText = line,
                            lastTranslatedText = translated,
                            activeSpeakerLabel = archetype.labelVi
                        )
                    }
                }
            }

            drainSpeechQueue()
        } catch (_: Throwable) {
            // Keep scanning resilient against transient OCR/translation failures
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun drainSpeechQueue() {
        val nowMs = System.currentTimeMillis()
        val item = speechQueue.pollNext(nowMs) ?: return
        val catchUpRate = speechQueue.computeCatchUpRate(prefs.speechRate, item.isOverlap)
        val style = TtsEmotionStylist.styleFor(
            text = item.text,
            role = item.role,
            archetype = item.archetype,
            baseRate = catchUpRate
        )
        ttsEngine.speak(
            utteranceId = "dub_${item.id}",
            text = item.text,
            archetype = item.archetype,
            speechRate = style.speechRate,
            pitch = style.pitch,
            volume = prefs.dubVolumeRatio
        )
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DubbingForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ViNextDubApp.CHANNEL_DUBBING)
            .setSmallIcon(R.drawable.ic_dub)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(openIntent)
            .addAction(R.drawable.ic_stop, getString(R.string.action_stop), stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scanJob?.cancel()
        scope.cancel()
        if (isBatteryReceiverRegistered) {
            try {
                unregisterReceiver(batteryReceiver)
            } catch (_: Throwable) {
            }
            isBatteryReceiverRegistered = false
        }
        stopService(Intent(this, FloatingOverlayService::class.java))
        speechQueue.clear()
        ttsEngine.shutdown()
        duckingController.restore()
        pitchMonitor?.release()
        pitchMonitor = null
        captureController?.release()
        captureController = null
        mediaProjection = null
        detector.close()
        translator.close()
        speakerMatcher.resetSession()
        DubState.reset()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.vinext.dub.action.START"
        const val ACTION_STOP = "com.vinext.dub.action.STOP"
        const val ACTION_TOGGLE_SCAN = "com.vinext.dub.action.TOGGLE_SCAN"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val NOTIFICATION_ID = 1001
    }
}
