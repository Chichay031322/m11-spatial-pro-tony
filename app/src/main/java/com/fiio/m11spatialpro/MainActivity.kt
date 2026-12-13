package com.fiio.m11spatialpro

import android.app.Activity
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private var equalizer: Equalizer? = null
    private var virtualizer: Virtualizer? = null
    private var bassBoost: BassBoost? = null
    private var reverb: PresetReverb? = null

    private lateinit var statusText: TextView
    private lateinit var masterSwitch: Switch
    private lateinit var virtSeek: SeekBar
    private lateinit var bassSeek: SeekBar
    private lateinit var warmthSeek: SeekBar
    private lateinit var balanceSeek: SeekBar

    private lateinit var virtVal: TextView
    private lateinit var bassVal: TextView
    private lateinit var warmthVal: TextView
    private lateinit var balanceVal: TextView

    // Modes: 0 = Sony 360, 1 = Atmos 3D, 2 = Tube Hall
    private var spatialMode = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        masterSwitch = findViewById(R.id.masterSwitch)
        virtSeek = findViewById(R.id.virtSeek)
        bassSeek = findViewById(R.id.bassSeek)
        warmthSeek = findViewById(R.id.warmthSeek)
        balanceSeek = findViewById(R.id.balanceSeek)

        virtVal = findViewById(R.id.virtVal)
        bassVal = findViewById(R.id.bassVal)
        warmthVal = findViewById(R.id.warmthVal)
        balanceVal = findViewById(R.id.balanceVal)

        initAudioEffects()

        masterSwitch.setOnCheckedChangeListener { _, isChecked ->
            equalizer?.enabled = isChecked
            virtualizer?.enabled = isChecked
            bassBoost?.enabled = isChecked
            reverb?.enabled = isChecked
            updateStatus(isChecked)
        }

        findViewById<Button>(R.id.btnSony360).setOnClickListener {
            spatialMode = 0
            virtSeek.progress = 85
            bassSeek.progress = 75
            warmthSeek.progress = 65
            applyAllDSP()
        }

        findViewById<Button>(R.id.btnAtmosCinema).setOnClickListener {
            spatialMode = 1
            virtSeek.progress = 95
            bassSeek.progress = 85
            warmthSeek.progress = 55
            applyAllDSP()
        }

        findViewById<Button>(R.id.btnTubeStage).setOnClickListener {
            spatialMode = 2
            virtSeek.progress = 70
            bassSeek.progress = 70
            warmthSeek.progress = 85
            applyAllDSP()
        }

        val seekListener = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                applyAllDSP()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        }

        virtSeek.setOnSeekBarChangeListener(seekListener)
        bassSeek.setOnSeekBarChangeListener(seekListener)
        warmthSeek.setOnSeekBarChangeListener(seekListener)

        balanceSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                applyBalance(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<Button>(R.id.centerBalanceBtn).setOnClickListener {
            balanceSeek.progress = 50
            applyBalance(50)
        }

        findViewById<Button>(R.id.resetButton).setOnClickListener {
            virtSeek.progress = 0
            bassSeek.progress = 0
            warmthSeek.progress = 0
            balanceSeek.progress = 50
            applyAllDSP()
            applyBalance(50)
        }

        applyAllDSP()
        applyBalance(50)
    }

    private fun initAudioEffects() {
        try {
            // Session 0 hooks into global audio mix on FiiO M11 (Android 7.0)
            equalizer = Equalizer(100, 0).apply { enabled = true }
            virtualizer = Virtualizer(100, 0).apply { enabled = true }
            bassBoost = BassBoost(100, 0).apply { enabled = true }
            reverb = PresetReverb(100, 0).apply { enabled = true }
            updateStatus(true)
        } catch (e: Exception) {
            statusText.text = "Status: Audio Hook Blocked (Disable Exclusive USB/D2P Mode)"
        }
    }

    private fun applyAllDSP() {
        val virtPct = virtSeek.progress
        val bassPct = bassSeek.progress
        val warmthPct = warmthSeek.progress

        virtVal.text = "$virtPct%"
        bassVal.text = "$bassPct%"
        warmthVal.text = "$warmthPct%"

        virtualizer?.let { virt ->
            if (virt.strengthSupported) {
                val maxVirt = if (spatialMode == 1) 950 else 850
                virt.setStrength(((virtPct / 100.0) * maxVirt).toInt().toShort())
            }
        }

        bassBoost?.let { bb ->
            if (bb.strengthSupported) {
                bb.setStrength(((bassPct / 100.0) * 750).toInt().toShort())
            }
        }

        reverb?.let { rev ->
            rev.preset = when {
                virtPct == 0 -> PresetReverb.PRESET_NONE
                spatialMode == 0 -> PresetReverb.PRESET_MEDIUMROOM
                spatialMode == 1 -> PresetReverb.PRESET_LARGEHALL
                else -> PresetReverb.PRESET_SMALLROOM
            }
        }

        val eq = equalizer ?: return
        val bands = eq.numberOfBands.toInt()
        val maxGain = (eq.bandLevelRange[1] * 0.72).toInt()

        for (i in 0 until bands) {
            val freqHz = eq.getCenterFreq(i.toShort()) / 1000
            val level: Short = when {
                freqHz <= 100 -> ((bassPct / 100.0) * maxGain).toInt().toShort()
                freqHz in 101..400 -> ((warmthPct / 100.0) * (maxGain * 0.65)).toInt().toShort()
                freqHz in 401..2500 -> {
                    val presenceFactor = if (spatialMode == 0) 0.45 else 0.25
                    ((warmthPct / 100.0) * (maxGain * presenceFactor)).toInt().toShort()
                }
                else -> {
                    val airFactor = if (spatialMode == 0) 0.70 else 0.55
                    ((virtPct / 100.0) * (maxGain * airFactor)).toInt().toShort()
                }
            }
            eq.setBandLevel(i.toShort(), level)
        }

        updateStatus(masterSwitch.isChecked)
    }

    private fun applyBalance(progress: Int) {
        val offset = (progress - 50) / 50.0f
        balanceVal.text = when {
            progress == 50 -> "Center (0)"
            progress < 50 -> "L ${50 - progress}%"
            else -> "R ${progress - 50}%"
        }

        try {
            Settings.System.putFloat(contentResolver, "master_balance", offset)
        } catch (_: Exception) {
        }
    }

    private fun updateStatus(active: Boolean) {
        val modeName = when (spatialMode) {
            0 -> "Sony 360"
            1 -> "Atmos 3D"
            else -> "Tube Hall"
        }
        statusText.text = if (active) {
            "Status: Active • $modeName Engine"
        } else {
            "Status: Bypassed"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        equalizer?.release()
        virtualizer?.release()
        bassBoost?.release()
        reverb?.release()
    }
}
