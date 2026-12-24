package com.vinext.dub.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.vinext.dub.R
import com.vinext.dub.core.DubPreferences
import com.vinext.dub.core.DubState
import com.vinext.dub.service.DubbingForegroundService
import com.vinext.dub.translate.LanguageModelManager
import com.vinext.dub.translate.LanguagePack
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: DubPreferences
    private val modelManager = LanguageModelManager()

    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvAudioStatus: TextView
    private lateinit var tvNotifyStatus: TextView
    private lateinit var tvBatteryStatus: TextView
    private lateinit var btnToggleDub: Button
    private lateinit var tvRuntimeStatus: TextView
    private lateinit var spinnerSourceLang: Spinner
    private lateinit var packContainer: LinearLayout

    private val requestAudioLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshPermissions()
        }

    private val requestNotifyLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshPermissions()
        }

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val intent = Intent(this, DubbingForegroundService::class.java).apply {
                    action = DubbingForegroundService.ACTION_START
                    putExtra(DubbingForegroundService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(DubbingForegroundService.EXTRA_RESULT_DATA, result.data)
                }
                ContextCompat.startForegroundService(this, intent)
                moveTaskToBack(true)
            } else {
                Toast.makeText(this, R.string.msg_projection_denied, Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = DubPreferences(this)

        bindViews()
        setupPermissionButtons()
        setupLanguageSpinner()
        setupLanguagePacks()
        observeRuntimeState()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        refreshPackStatuses()
    }

    private fun bindViews() {
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        tvAudioStatus = findViewById(R.id.tvAudioStatus)
        tvNotifyStatus = findViewById(R.id.tvNotifyStatus)
        tvBatteryStatus = findViewById(R.id.tvBatteryStatus)
        btnToggleDub = findViewById(R.id.btnToggleDub)
        tvRuntimeStatus = findViewById(R.id.tvRuntimeStatus)
        spinnerSourceLang = findViewById(R.id.spinnerSourceLang)
        packContainer = findViewById(R.id.packContainer)

        btnToggleDub.setOnClickListener {
            if (DubState.state.value.isServiceRunning) {
                startService(
                    Intent(this, DubbingForegroundService::class.java).apply {
                        action = DubbingForegroundService.ACTION_STOP
                    }
                )
            } else {
                val perm = PermissionChecker.check(this)
                if (!perm.overlayGranted || !perm.recordAudioGranted) {
                    Toast.makeText(this, R.string.msg_grant_permissions_first, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projectionLauncher.launch(mpm.createScreenCaptureIntent())
            }
        }
    }

    @SuppressLint("BatteryLife")
    private fun setupPermissionButtons() {
        findViewById<Button>(R.id.btnGrantOverlay).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnGrantAudio).setOnClickListener {
            requestAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        findViewById<Button>(R.id.btnGrantNotify).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                refreshPermissions()
            }
        }

        findViewById<Button>(R.id.btnGrantBattery).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun setupLanguageSpinner() {
        val packs = modelManager.supportedPacks
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            packs.map { it.labelVi }
        )
        spinnerSourceLang.adapter = adapter
        val selectedIndex = packs.indexOfFirst { it.code == prefs.sourceLanguageCode }.coerceAtLeast(0)
        spinnerSourceLang.setSelection(selectedIndex)
        spinnerSourceLang.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                prefs.sourceLanguageCode = packs[position].code
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun setupLanguagePacks() {
        packContainer.removeAllViews()
        for (pack in modelManager.supportedPacks) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 12, 0, 12)
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val label = TextView(this).apply {
                text = pack.labelVi
                textSize = 14f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnAction = Button(this).apply {
                tag = "btn_${pack.code}"
                text = getString(R.string.action_download)
            }

            val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                tag = "prog_${pack.code}"
                isIndeterminate = true
                visibility = View.GONE
            }

            btnAction.setOnClickListener {
                handlePackAction(pack, btnAction, progress)
            }

            topRow.addView(label)
            topRow.addView(btnAction)
            row.addView(topRow)
            row.addView(progress)
            packContainer.addView(row)
        }
        refreshPackStatuses()
    }

    private fun handlePackAction(pack: LanguagePack, btn: Button, progress: ProgressBar) {
        lifecycleScope.launch {
            btn.isEnabled = false
            progress.visibility = View.VISIBLE
            try {
                if (modelManager.isDownloaded(pack)) {
                    modelManager.delete(pack)
                    btn.text = getString(R.string.action_download)
                } else {
                    modelManager.download(pack)
                    btn.text = getString(R.string.action_delete)
                }
            } catch (e: Throwable) {
                Toast.makeText(
                    this@MainActivity,
                    "${pack.labelVi}: ${e.localizedMessage ?: "Lỗi"}",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                progress.visibility = View.GONE
                btn.isEnabled = true
            }
        }
    }

    private fun refreshPackStatuses() {
        lifecycleScope.launch {
            for (pack in modelManager.supportedPacks) {
                val btn = packContainer.findViewWithTag<Button>("btn_${pack.code}") ?: continue
                val downloaded = modelManager.isDownloaded(pack)
                btn.text = if (downloaded) {
                    getString(R.string.action_delete)
                } else {
                    getString(R.string.action_download)
                }
            }
        }
    }

    private fun refreshPermissions() {
        val status = PermissionChecker.check(this)
        updateStatusLabel(tvOverlayStatus, status.overlayGranted)
        updateStatusLabel(tvAudioStatus, status.recordAudioGranted)
        updateStatusLabel(tvNotifyStatus, status.notificationGranted)
        updateStatusLabel(tvBatteryStatus, status.batteryUnrestricted)
    }

    private fun updateStatusLabel(tv: TextView, granted: Boolean) {
        tv.text = if (granted) getString(R.string.status_granted) else getString(R.string.status_missing)
        tv.setTextColor(
            ContextCompat.getColor(
                this,
                if (granted) R.color.accent_green else R.color.accent_amber
            )
        )
    }

    private fun observeRuntimeState() {
        lifecycleScope.launch {
            DubState.state.collect { st ->
                btnToggleDub.text = if (st.isServiceRunning) {
                    getString(R.string.btn_stop_dub)
                } else {
                    getString(R.string.btn_start_dub)
                }
                tvRuntimeStatus.text = if (st.isServiceRunning) {
                    val base = "Đang chạy • Quét mỗi ${st.captureIntervalMs}ms • ${String.format("%.1f", st.batteryTempCelsius)}°C"
                    if (st.lastTranslatedText.isNotBlank()) {
                        "$base\n${st.activeSpeakerLabel}: ${st.lastTranslatedText}"
                    } else {
                        base
                    }
                } else {
                    getString(R.string.status_idle)
                }
            }
        }
    }
}
