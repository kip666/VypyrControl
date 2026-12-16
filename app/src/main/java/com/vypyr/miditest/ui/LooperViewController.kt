package com.vypyr.miditest.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import com.vypyr.miditest.R
import com.vypyr.miditest.data.PresetStore
import com.vypyr.miditest.midi.VypyrMidiManager
import com.vypyr.miditest.midi.VypyrMidiProtocol

class LooperViewController(
    private val context: Context,
    root: View,
    private val midi: VypyrMidiManager,
    private val store: PresetStore,
    private val onKeepAwakeChanged: (Boolean) -> Unit,
    private val onLiveLevelAdjusted: (cc: Int, value: Int) -> Unit
) {
    private enum class LooperState {
        READY,
        COUNT_IN,
        RECORDING,
        PLAYING,
        OVERDUBBING,
        STOPPED,
        CLEARING
    }

    private val viewStateLed: View = root.findViewById(R.id.viewLooperStateLed)
    private val tvState: TextView = root.findViewById(R.id.tvLooperState)
    private val tvTimer: TextView = root.findViewById(R.id.tvLooperTimer)
    private val progressLooper: ProgressBar = root.findViewById(R.id.progressLooper)
    private val tvHint: TextView = root.findViewById(R.id.tvLooperHint)
    private val tvLength: TextView = root.findViewById(R.id.tvLooperLength)

    private val btnCountIn0: TextView = root.findViewById(R.id.btnCountIn0)
    private val btnCountIn2: TextView = root.findViewById(R.id.btnCountIn2)
    private val btnCountIn4: TextView = root.findViewById(R.id.btnCountIn4)
    private val btnSyncUi: TextView = root.findViewById(R.id.btnLooperSyncUi)

    private val padRecPlay: LinearLayout = root.findViewById(R.id.padLooperRecPlay)
    private val tvPadRecPlayTitle: TextView = root.findViewById(R.id.tvPadRecPlayTitle)
    private val tvPadRecPlaySub: TextView = root.findViewById(R.id.tvPadRecPlaySub)

    private val padStop: LinearLayout = root.findViewById(R.id.padLooperStop)
    private val padClear: LinearLayout = root.findViewById(R.id.padLooperClear)
    private val tvPadClearTitle: TextView = root.findViewById(R.id.tvPadClearTitle)
    private val tvPadClearSub: TextView = root.findViewById(R.id.tvPadClearSub)

    private val tvLiveLevelLabel: TextView = root.findViewById(R.id.tvLooperLiveLevelLabel)
    private val tvLiveLevelValue: TextView = root.findViewById(R.id.tvLooperLiveLevelValue)
    private val btnLooperUnity: TextView = root.findViewById(R.id.btnLooperUnity)
    private val seekLiveLevel: SeekBar = root.findViewById(R.id.seekLooperLiveLevel)
    private val switchKeepAwake: SwitchCompat = root.findViewById(R.id.switchKeepAwake)

    private val handler = Handler(Looper.getMainLooper())
    private var state: LooperState = LooperState.READY
    private var phaseStartMs: Long = 0L
    private var loopDurationMs: Long = 0L

    private var recPlayHeldMidi: Boolean = false
    private var stopHeldMidi: Boolean = false
    private var stopPressStartMs: Long = 0L
    private var manualHoldCleared: Boolean = false

    private var countInEndMs: Long = 0L
    private var clearEndMs: Long = 0L

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateTick()
            handler.postDelayed(this, 50L)
        }
    }

    init {
        setupCountInButtons()
        setupTouchPads()
        setupLiveLevelControl()

        btnSyncUi.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            resetUiOnly()
        }

        switchKeepAwake.isChecked = store.keepScreenOn
        switchKeepAwake.setOnCheckedChangeListener { _, checked ->
            store.keepScreenOn = checked
            onKeepAwakeChanged(checked)
        }

        renderState()
        handler.post(tickRunnable)
    }

    fun onAmpProfileChanged() {
        val profile = store.ampProfile
        tvLiveLevelLabel.text = "LIVE MIX • ${profile.liveLevelLabel}"
    }

    fun syncLiveLevel(cc: Int, value: Int) {
        if (cc != store.ampProfile.liveLevelCc) return
        val clamped = value.coerceIn(0, 127)
        seekLiveLevel.progress = clamped
        tvLiveLevelValue.text = clamped.toString()
    }

    private fun setupLiveLevelControl() {
        onAmpProfileChanged()
        var lastSentMs = 0L

        seekLiveLevel.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                tvLiveLevelValue.text = progress.toString()
                if (!fromUser) return
                val now = SystemClock.elapsedRealtime()
                if (now - lastSentMs >= 25L) {
                    lastSentMs = now
                    sendLiveLevel(progress)
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) = Unit

            override fun onStopTrackingTouch(sb: SeekBar?) {
                val value = sb?.progress ?: return
                sendLiveLevel(value)
            }
        })

        btnLooperUnity.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            seekLiveLevel.progress = 127
            tvLiveLevelValue.text = "127"
            sendLiveLevel(127)
        }
    }

    private fun sendLiveLevel(value: Int) {
        val profile = store.ampProfile
        midi.send(
            VypyrMidiProtocol.controlChange(store.midiChannel, profile.liveLevelCc, value),
            "${profile.liveLevelLabel} = $value"
        )
        onLiveLevelAdjusted(profile.liveLevelCc, value)
    }

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
    }

    private fun setupCountInButtons() {
        val options = listOf(0 to btnCountIn0, 2 to btnCountIn2, 4 to btnCountIn4)
        fun refreshPills() {
            val selected = store.looperCountInSec
            options.forEach { (sec, view) ->
                val isSelected = sec == selected
                view.background = UiHelpers.roundedBox(
                    context,
                    fillColor = if (isSelected) Color.parseColor("#2A2E3D") else Color.parseColor("#1E212B"),
                    strokeColor = if (isSelected) Color.parseColor("#EF4444") else Color.parseColor("#2B2F3D"),
                    strokeDp = if (isSelected) 2 else 1,
                    radiusDp = 10
                )
                view.setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#9CA3AF"))
            }
        }

        options.forEach { (sec, view) ->
            view.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                store.looperCountInSec = sec
                refreshPills()
            }
        }
        refreshPills()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchPads() {
        // Primary REC / PLAY / OVERDUB pad — fires immediately on ACTION_DOWN for tight timing
        padRecPlay.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    v.scaleX = 0.985f
                    v.scaleY = 0.985f
                    handleRecPlayDown()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                    handleRecPlayUp()
                    true
                }
                else -> false
            }
        }

        // STOP pad — fires Note 0x02 on ACTION_DOWN and Note Off on ACTION_UP (supports real hold-to-clear)
        padStop.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    v.scaleX = 0.98f
                    v.scaleY = 0.98f
                    handleStopDown()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                    handleStopUp()
                    true
                }
                else -> false
            }
        }

        // One-Tap Auto-Clear button (holds Note 0x02 for 1.8s automatically)
        padClear.setOnClickListener { v ->
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            triggerAutoClear()
        }
    }

    private fun handleRecPlayDown() {
        if (state == LooperState.CLEARING) return

        // Tapping REC/PLAY during count-in cancels the count-in
        if (state == LooperState.COUNT_IN) {
            state = LooperState.READY
            renderState()
            return
        }

        // Optional Count-In before initial recording
        if (state == LooperState.READY && store.looperCountInSec > 0) {
            state = LooperState.COUNT_IN
            countInEndMs = SystemClock.elapsedRealtime() + store.looperCountInSec * 1000L
            renderState()
            return
        }

        // Immediate MIDI Note On 0x00
        sendNoteOn(VypyrMidiProtocol.NOTE_LOOPER_REC_PLAY, "Looper REC/PLAY")
        recPlayHeldMidi = true
        advanceLooperFromRecPlay()
    }

    private fun handleRecPlayUp() {
        if (recPlayHeldMidi) {
            recPlayHeldMidi = false
            sendNoteOff(VypyrMidiProtocol.NOTE_LOOPER_REC_PLAY, "Looper REC/PLAY Rel")
        }
    }

    private fun advanceLooperFromRecPlay() {
        val now = SystemClock.elapsedRealtime()
        when (state) {
            LooperState.READY, LooperState.COUNT_IN -> {
                state = LooperState.RECORDING
                phaseStartMs = now
                loopDurationMs = 0L
            }
            LooperState.RECORDING -> {
                loopDurationMs = (now - phaseStartMs).coerceIn(200L, 30_000L)
                state = LooperState.PLAYING
                phaseStartMs = now
            }
            LooperState.PLAYING -> {
                state = LooperState.OVERDUBBING
            }
            LooperState.OVERDUBBING -> {
                state = LooperState.PLAYING
            }
            LooperState.STOPPED -> {
                state = LooperState.PLAYING
                phaseStartMs = now
            }
            LooperState.CLEARING -> Unit
        }
        renderState()
    }

    private fun handleStopDown() {
        if (state == LooperState.CLEARING) return
        if (state == LooperState.COUNT_IN) {
            state = LooperState.READY
            renderState()
            return
        }

        sendNoteOn(VypyrMidiProtocol.NOTE_LOOPER_STOP_RESET, "Looper STOP/HOLD")
        stopHeldMidi = true
        stopPressStartMs = SystemClock.elapsedRealtime()
        manualHoldCleared = false

        if (state == LooperState.RECORDING) {
            loopDurationMs = (stopPressStartMs - phaseStartMs).coerceIn(200L, 30_000L)
        }
        if (state == LooperState.RECORDING || state == LooperState.PLAYING || state == LooperState.OVERDUBBING) {
            state = LooperState.STOPPED
            renderState()
        }
    }

    private fun handleStopUp() {
        if (stopHeldMidi) {
            stopHeldMidi = false
            sendNoteOff(VypyrMidiProtocol.NOTE_LOOPER_STOP_RESET, "Looper STOP Rel")
            if (manualHoldCleared) {
                manualHoldCleared = false
            }
        }
    }

    private fun triggerAutoClear() {
        if (state == LooperState.CLEARING) return

        // Release any active note first
        if (recPlayHeldMidi) {
            recPlayHeldMidi = false
            sendNoteOff(VypyrMidiProtocol.NOTE_LOOPER_REC_PLAY, "Looper REC/PLAY Rel")
        }
        if (stopHeldMidi) {
            stopHeldMidi = false
            sendNoteOff(VypyrMidiProtocol.NOTE_LOOPER_STOP_RESET, "Looper STOP Rel")
        }

        val holdMs = store.looperClearHoldMs
        state = LooperState.CLEARING
        clearEndMs = SystemClock.elapsedRealtime() + holdMs
        sendNoteOn(VypyrMidiProtocol.NOTE_LOOPER_STOP_RESET, "Looper CLEAR Hold Start")
        renderState()
    }

    private fun resetUiOnly() {
        state = LooperState.READY
        loopDurationMs = 0L
        phaseStartMs = 0L
        renderState()
    }

    private fun updateTick() {
        val now = SystemClock.elapsedRealtime()

        // Manual hold-to-clear detection while holding STOP pad
        if (stopHeldMidi && !manualHoldCleared && (now - stopPressStartMs) >= store.looperClearHoldMs) {
            manualHoldCleared = true
            loopDurationMs = 0L
            state = LooperState.READY
            padStop.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            renderState()
        }

        when (state) {
            LooperState.COUNT_IN -> {
                val remainingMs = (countInEndMs - now).coerceAtLeast(0L)
                val secLeft = remainingMs / 1000.0
                tvTimer.text = String.format("%.1f s", secLeft)
                val totalMs = (store.looperCountInSec * 1000L).coerceAtLeast(1L)
                progressLooper.progress = (((totalMs - remainingMs) * 1000L) / totalMs).toInt().coerceIn(0, 1000)

                if (remainingMs <= 0L) {
                    // Fire clean 120ms pulse for REC start
                    sendNoteOn(VypyrMidiProtocol.NOTE_LOOPER_REC_PLAY, "Looper REC (Count-In)")
                    handler.postDelayed({
                        sendNoteOff(VypyrMidiProtocol.NOTE_LOOPER_REC_PLAY, "Looper REC Rel")
                    }, 120L)
                    padRecPlay.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    advanceLooperFromRecPlay()
                }
            }

            LooperState.RECORDING -> {
                val elapsedMs = now - phaseStartMs
                val sec = elapsedMs / 1000.0
                tvTimer.text = String.format("%04.1f s", sec)
                progressLooper.progress = ((elapsedMs * 1000L) / 30_000L).toInt().coerceIn(0, 1000)
                if (elapsedMs >= 30_000L) {
                    loopDurationMs = 30_000L
                    state = LooperState.PLAYING
                    phaseStartMs = now
                    renderState()
                }
            }

            LooperState.PLAYING, LooperState.OVERDUBBING -> {
                val dur = loopDurationMs.coerceAtLeast(1000L)
                val posMs = (now - phaseStartMs) % dur
                tvTimer.text = String.format("%04.1f s", posMs / 1000.0)
                progressLooper.progress = ((posMs * 1000L) / dur).toInt().coerceIn(0, 1000)
            }

            LooperState.CLEARING -> {
                val holdMs = store.looperClearHoldMs.coerceAtLeast(500L)
                val remainingMs = (clearEndMs - now).coerceAtLeast(0L)
                val progress = (((holdMs - remainingMs) * 1000L) / holdMs).toInt().coerceIn(0, 1000)
                progressLooper.progress = progress
                tvTimer.text = String.format("%.1f s", remainingMs / 1000.0)

                if (remainingMs <= 0L) {
                    sendNoteOff(VypyrMidiProtocol.NOTE_LOOPER_STOP_RESET, "Looper CLEAR Hold Done")
                    loopDurationMs = 0L
                    state = LooperState.READY
                    padClear.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    renderState()
                }
            }

            LooperState.READY -> {
                tvTimer.text = "00.0 s"
                progressLooper.progress = 0
            }

            LooperState.STOPPED -> {
                tvTimer.text = "00.0 s"
                progressLooper.progress = 0
            }
        }
    }

    private fun renderState() {
        val colorGray = Color.parseColor("#6B7280")
        val colorRed = Color.parseColor("#EF4444")
        val colorGreen = Color.parseColor("#22C55E")
        val colorAmber = Color.parseColor("#F59E0B")
        val colorCyan = Color.parseColor("#38BDF8")
        val cardFill = Color.parseColor("#161820")
        val subtleBorder = Color.parseColor("#2B2F3D")

        tvLength.text = if (loopDurationMs > 0L) {
            String.format("LOOP: %.1fs", loopDurationMs / 1000.0)
        } else {
            "LOOP: --.-s"
        }

        when (state) {
            LooperState.READY -> {
                viewStateLed.background = UiHelpers.circleDot(colorGray)
                tvState.text = "READY"
                tvState.setTextColor(Color.parseColor("#F3F4F6"))
                progressLooper.progressTintList = ColorStateList.valueOf(colorRed)
                tvHint.text = "Tap REC / PLAY to start recording (max 30s)"

                tvPadRecPlayTitle.text = "REC"
                tvPadRecPlayTitle.setTextColor(colorRed)
                tvPadRecPlaySub.text = "Tap to start recording • Note 0x00"
                padRecPlay.background = UiHelpers.roundedBox(context, Color.parseColor("#1F1418"), colorRed, 2, 18)
                padStop.background = UiHelpers.roundedBox(context, cardFill, subtleBorder, 1, 16)
                padClear.background = UiHelpers.roundedBox(context, cardFill, subtleBorder, 1, 16)
                tvPadClearTitle.text = "CLEAR LOOP"
                tvPadClearSub.text = "Auto-hold reset\n(Note 0x02 • ${String.format("%.1fs", store.looperClearHoldMs / 1000.0)})"
            }

            LooperState.COUNT_IN -> {
                viewStateLed.background = UiHelpers.circleDot(colorCyan)
                tvState.text = "COUNT-IN..."
                tvState.setTextColor(colorCyan)
                progressLooper.progressTintList = ColorStateList.valueOf(colorCyan)
                tvHint.text = "Get ready to play! Tap again to cancel"

                tvPadRecPlayTitle.text = "CANCEL"
                tvPadRecPlayTitle.setTextColor(colorCyan)
                tvPadRecPlaySub.text = "Recording starts automatically at 0.0s"
                padRecPlay.background = UiHelpers.roundedBox(context, Color.parseColor("#121D26"), colorCyan, 2, 18)
            }

            LooperState.RECORDING -> {
                viewStateLed.background = UiHelpers.circleDot(colorRed)
                tvState.text = "● RECORDING"
                tvState.setTextColor(colorRed)
                progressLooper.progressTintList = ColorStateList.valueOf(colorRed)
                tvHint.text = "Tap PLAY to close loop & start playback"

                tvPadRecPlayTitle.text = "PLAY"
                tvPadRecPlayTitle.setTextColor(Color.WHITE)
                tvPadRecPlaySub.text = "Finish recording & loop immediately"
                padRecPlay.background = UiHelpers.roundedBox(context, Color.parseColor("#3B1217"), colorRed, 3, 18)
            }

            LooperState.PLAYING -> {
                viewStateLed.background = UiHelpers.circleDot(colorGreen)
                tvState.text = "▶ PLAYING"
                tvState.setTextColor(colorGreen)
                progressLooper.progressTintList = ColorStateList.valueOf(colorGreen)
                tvHint.text = "Tap OVERDUB to layer • Tap STOP to pause"

                tvPadRecPlayTitle.text = "OVERDUB"
                tvPadRecPlayTitle.setTextColor(colorGreen)
                tvPadRecPlaySub.text = "Add another layer on top of the loop"
                padRecPlay.background = UiHelpers.roundedBox(context, Color.parseColor("#11261A"), colorGreen, 2, 18)
                padStop.background = UiHelpers.roundedBox(context, Color.parseColor("#1D1F28"), Color.parseColor("#9CA3AF"), 2, 16)
            }

            LooperState.OVERDUBBING -> {
                viewStateLed.background = UiHelpers.circleDot(colorAmber)
                tvState.text = "● OVERDUBBING"
                tvState.setTextColor(colorAmber)
                progressLooper.progressTintList = ColorStateList.valueOf(colorAmber)
                tvHint.text = "Layering guitar • Tap PLAY to stop overdub"

                tvPadRecPlayTitle.text = "PLAY"
                tvPadRecPlayTitle.setTextColor(colorAmber)
                tvPadRecPlaySub.text = "Return to playback"
                padRecPlay.background = UiHelpers.roundedBox(context, Color.parseColor("#2B2010"), colorAmber, 3, 18)
            }

            LooperState.STOPPED -> {
                viewStateLed.background = UiHelpers.circleDot(colorAmber)
                tvState.text = "■ STOPPED"
                tvState.setTextColor(colorAmber)
                progressLooper.progressTintList = ColorStateList.valueOf(colorAmber)
                tvHint.text = "Loop saved in memory • Tap PLAY or CLEAR"

                tvPadRecPlayTitle.text = "PLAY"
                tvPadRecPlayTitle.setTextColor(colorGreen)
                tvPadRecPlaySub.text = "Resume loop playback"
                padRecPlay.background = UiHelpers.roundedBox(context, Color.parseColor("#14221B"), colorGreen, 2, 18)
                padStop.background = UiHelpers.roundedBox(context, cardFill, subtleBorder, 1, 16)
                padClear.background = UiHelpers.roundedBox(context, Color.parseColor("#261D12"), colorAmber, 2, 16)
            }

            LooperState.CLEARING -> {
                viewStateLed.background = UiHelpers.circleDot(colorAmber)
                tvState.text = "CLEARING LOOP..."
                tvState.setTextColor(colorAmber)
                progressLooper.progressTintList = ColorStateList.valueOf(colorAmber)
                tvHint.text = "Holding Note 0x02 to erase amp looper memory"

                tvPadClearTitle.text = "ERASING..."
                tvPadClearSub.text = "Holding MIDI reset"
                padClear.background = UiHelpers.roundedBox(context, Color.parseColor("#33230E"), colorAmber, 3, 16)
            }
        }
    }

    private fun sendNoteOn(note: Int, desc: String) {
        midi.send(VypyrMidiProtocol.noteOn(store.midiChannel, note, 127), desc)
    }

    private fun sendNoteOff(note: Int, desc: String) {
        midi.send(
            VypyrMidiProtocol.noteOff(store.midiChannel, note, store.useNoteOnZeroForOff),
            desc
        )
    }
}
