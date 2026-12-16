package com.vypyr.miditest

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.vypyr.miditest.data.PresetStore
import com.vypyr.miditest.midi.VypyrMidiManager
import com.vypyr.miditest.midi.VypyrMidiProtocol
import com.vypyr.miditest.ui.AmpFxViewController
import com.vypyr.miditest.ui.LooperViewController
import com.vypyr.miditest.ui.MidiLabViewController
import com.vypyr.miditest.ui.PresetsViewController
import com.vypyr.miditest.ui.UiHelpers
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), VypyrMidiManager.Listener {

    private lateinit var store: PresetStore
    private lateinit var midi: VypyrMidiManager

    private lateinit var viewConnLed: View
    private lateinit var tvHeaderDevice: TextView
    private lateinit var btnHeaderTuner: TextView
    private lateinit var btnHeaderTap: TextView
    private lateinit var btnHeaderReconnect: ImageButton

    private lateinit var containerPresets: View
    private lateinit var containerLooper: View
    private lateinit var containerAmpFx: View
    private lateinit var containerMidiLab: View
    private lateinit var bottomNav: BottomNavigationView

    private lateinit var presetsController: PresetsViewController
    private lateinit var looperController: LooperViewController
    private lateinit var ampFxController: AmpFxViewController
    private lateinit var midiLabController: MidiLabViewController

    private val handler = Handler(Looper.getMainLooper())
    private var tunerActive: Boolean = false
    private val tapTimestamps = ArrayDeque<Long>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = PresetStore(this)
        midi = VypyrMidiManager(this)

        applyKeepScreenOn(store.keepScreenOn)

        viewConnLed = findViewById(R.id.viewConnLed)
        tvHeaderDevice = findViewById(R.id.tvHeaderDevice)
        btnHeaderTuner = findViewById(R.id.btnHeaderTuner)
        btnHeaderTap = findViewById(R.id.btnHeaderTap)
        btnHeaderReconnect = findViewById(R.id.btnHeaderReconnect)

        containerPresets = findViewById(R.id.containerPresets)
        containerLooper = findViewById(R.id.containerLooper)
        containerAmpFx = findViewById(R.id.containerAmpFx)
        containerMidiLab = findViewById(R.id.containerMidiLab)
        bottomNav = findViewById(R.id.bottomNav)

        presetsController = PresetsViewController(this, containerPresets, midi, store)
        looperController = LooperViewController(
            this,
            containerLooper,
            midi,
            store,
            onKeepAwakeChanged = { keepAwake -> applyKeepScreenOn(keepAwake) },
            onLiveLevelAdjusted = { cc, value -> ampFxController.syncSliderValue(cc, value) }
        )
        ampFxController = AmpFxViewController(this, containerAmpFx, midi, store) { cc, value ->
            looperController.syncLiveLevel(cc, value)
        }
        midiLabController = MidiLabViewController(this, containerMidiLab, midi, store) {
            ampFxController.onAmpProfileChanged()
            looperController.onAmpProfileChanged()
        }

        setupHeaderActions()
        setupBottomNav()

        midi.addListener(this)
        midi.start()
    }

    private fun setupHeaderActions() {
        btnHeaderReconnect.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            midi.scanAndConnect()
        }

        btnHeaderTuner.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            tunerActive = !tunerActive
            val ch = store.midiChannel
            if (tunerActive) {
                midi.send(VypyrMidiProtocol.noteOn(ch, VypyrMidiProtocol.NOTE_TUNER, 127), "Tuner ON")
            } else {
                midi.send(VypyrMidiProtocol.noteOn(ch, VypyrMidiProtocol.NOTE_TUNER, 0), "Tuner OFF")
            }
            renderTunerButton()
        }
        renderTunerButton()

        btnHeaderTap.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            sendTapTempo()
        }
    }

    private fun renderTunerButton() {
        if (tunerActive) {
            btnHeaderTuner.background = UiHelpers.roundedBox(
                this,
                fillColor = Color.parseColor("#2A2010"),
                strokeColor = Color.parseColor("#F59E0B"),
                strokeDp = 2,
                radiusDp = 10
            )
            btnHeaderTuner.setTextColor(Color.parseColor("#F59E0B"))
        } else {
            btnHeaderTuner.background = UiHelpers.roundedBox(
                this,
                fillColor = Color.parseColor("#1E212B"),
                strokeColor = Color.parseColor("#2B2F3D"),
                strokeDp = 1,
                radiusDp = 10
            )
            btnHeaderTuner.setTextColor(Color.parseColor("#9CA3AF"))
        }
    }

    private fun sendTapTempo() {
        val now = SystemClock.elapsedRealtime()
        if (tapTimestamps.isNotEmpty() && now - tapTimestamps.last() > 2200L) {
            tapTimestamps.clear()
        }
        tapTimestamps.addLast(now)
        while (tapTimestamps.size > 4) {
            tapTimestamps.removeFirst()
        }

        if (tapTimestamps.size >= 2) {
            val intervals = tapTimestamps.zipWithNext { a, b -> b - a }
            val avgMs = intervals.average()
            if (avgMs > 150.0) {
                val bpm = (60_000.0 / avgMs).roundToInt().coerceIn(30, 300)
                btnHeaderTap.text = "$bpm BPM"
            }
        } else {
            btnHeaderTap.text = "TAP"
        }

        // Flash cyan border briefly on tap
        btnHeaderTap.background = UiHelpers.roundedBox(
            this,
            fillColor = Color.parseColor("#122634"),
            strokeColor = Color.parseColor("#38BDF8"),
            strokeDp = 2,
            radiusDp = 10
        )
        handler.postDelayed({
            btnHeaderTap.background = UiHelpers.roundedBox(
                this,
                fillColor = Color.parseColor("#1E212B"),
                strokeColor = Color.parseColor("#2B2F3D"),
                strokeDp = 1,
                radiusDp = 10
            )
        }, 110L)

        val ch = store.midiChannel
        when (store.tapTempoMode) {
            0 -> { // VIP CC 56
                midi.send(VypyrMidiProtocol.controlChange(ch, VypyrMidiProtocol.CC_TAP_TEMPO, 127), "Tap Tempo (CC 56)")
                handler.postDelayed({
                    midi.send(VypyrMidiProtocol.controlChange(ch, VypyrMidiProtocol.CC_TAP_TEMPO, 0), "Tap Tempo Rel")
                }, 40L)
            }
            1 -> { // Sanpera Note 11
                midi.send(VypyrMidiProtocol.noteOn(ch, VypyrMidiProtocol.NOTE_TAP_TEMPO, 127), "Tap Tempo (Note 11)")
            }
            else -> { // Both
                midi.send(VypyrMidiProtocol.controlChange(ch, VypyrMidiProtocol.CC_TAP_TEMPO, 127), "Tap Tempo (CC 56)")
                midi.send(VypyrMidiProtocol.noteOn(ch, VypyrMidiProtocol.NOTE_TAP_TEMPO, 127), "Tap Tempo (Note 11)")
                handler.postDelayed({
                    midi.send(VypyrMidiProtocol.controlChange(ch, VypyrMidiProtocol.CC_TAP_TEMPO, 0), "Tap Tempo Rel")
                }, 40L)
            }
        }
    }

    private fun setupBottomNav() {
        bottomNav.setOnItemSelectedListener { item ->
            containerPresets.visibility = if (item.itemId == R.id.nav_presets) View.VISIBLE else View.GONE
            containerLooper.visibility = if (item.itemId == R.id.nav_looper) View.VISIBLE else View.GONE
            containerAmpFx.visibility = if (item.itemId == R.id.nav_amp_fx) View.VISIBLE else View.GONE
            containerMidiLab.visibility = if (item.itemId == R.id.nav_midi_lab) View.VISIBLE else View.GONE
            true
        }
        bottomNav.selectedItemId = R.id.nav_looper
    }

    private fun applyKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onConnectionChanged(connected: Boolean, deviceName: String) {
        tvHeaderDevice.text = deviceName
        val ledColor = if (connected) {
            Color.parseColor("#22C55E")
        } else {
            Color.parseColor("#F59E0B")
        }
        viewConnLed.background = UiHelpers.circleDot(ledColor)
        tvHeaderDevice.setTextColor(
            if (connected) Color.parseColor("#22C55E") else Color.parseColor("#9CA3AF")
        )
    }

    override fun onMidiLog(type: VypyrMidiManager.LogType, message: String) {
        midiLabController.appendLog(type, message)
    }

    override fun onMidiReceived(bytes: ByteArray) {
        if (bytes.size < 2) return
        val status = bytes[0].toInt() and 0xF0
        val data1 = bytes[1].toInt() and 0x7F
        when (status) {
            VypyrMidiProtocol.STATUS_PROGRAM_CHANGE -> {
                presetsController.onIncomingProgramChange(data1)
            }
            VypyrMidiProtocol.STATUS_CONTROL_CHANGE -> {
                if (bytes.size >= 3) {
                    val data2 = bytes[2].toInt() and 0x7F
                    ampFxController.onIncomingControlChange(data1, data2)
                    looperController.syncLiveLevel(data1, data2)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        looperController.destroy()
        midi.removeListener(this)
        midi.stop()
    }
}
