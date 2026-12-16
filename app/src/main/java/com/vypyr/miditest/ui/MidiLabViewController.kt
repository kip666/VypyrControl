package com.vypyr.miditest.ui

import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.Spannable
import android.text.SpannableString
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import com.vypyr.miditest.R
import com.vypyr.miditest.data.PresetStore
import com.vypyr.miditest.midi.VypyrMidiManager
import com.vypyr.miditest.midi.VypyrMidiProtocol
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MidiLabViewController(
    private val context: Context,
    root: View,
    private val midi: VypyrMidiManager,
    private val store: PresetStore,
    private val onAmpProfileChanged: () -> Unit
) {
    private val spinnerAmpProfile: Spinner = root.findViewById(R.id.spinnerAmpProfile)
    private val etChannel: EditText = root.findViewById(R.id.etLabChannel)
    private val spinnerTapMode: Spinner = root.findViewById(R.id.spinnerTapMode)
    private val switchNoteOffMode: SwitchCompat = root.findViewById(R.id.switchNoteOffMode)

    private val spinnerRawType: Spinner = root.findViewById(R.id.spinnerRawType)
    private val etRawData1: EditText = root.findViewById(R.id.etRawData1)
    private val etRawData2: EditText = root.findViewById(R.id.etRawData2)
    private val btnRawSend: TextView = root.findViewById(R.id.btnRawSend)

    private val btnClearLog: TextView = root.findViewById(R.id.btnLabClearLog)
    private val scrollLog: ScrollView = root.findViewById(R.id.scrollLabLog)
    private val tvLog: TextView = root.findViewById(R.id.tvLabLog)

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private var logLineCount = 0

    init {
        setupSettings()
        setupRawSender()
        btnClearLog.setOnClickListener {
            tvLog.text = ""
            logLineCount = 0
        }
    }

    private fun setupSettings() {
        val profiles = VypyrMidiProtocol.AmpProfile.entries
        val profileAdapter = ArrayAdapter(context, R.layout.item_spinner_dark, profiles.map { it.displayName })
        profileAdapter.setDropDownViewResource(R.layout.item_spinner_dark)
        spinnerAmpProfile.adapter = profileAdapter
        spinnerAmpProfile.setSelection(store.ampProfile.id.coerceIn(0, profiles.lastIndex))
        var suppressProfileInit = true
        spinnerAmpProfile.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressProfileInit) {
                    suppressProfileInit = false
                    return
                }
                val selected = profiles[position]
                store.ampProfile = selected
                if (selected == VypyrMidiProtocol.AmpProfile.GEN1_MIDI) {
                    store.tapTempoMode = 1
                    spinnerTapMode.setSelection(1)
                }
                onAmpProfileChanged()
                appendLog(VypyrMidiManager.LogType.INFO, "Amp profile switched to ${selected.displayName}")
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        etChannel.setText((store.midiChannel + 1).toString())
        etChannel.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val parsed = s?.toString()?.toIntOrNull() ?: return
                if (parsed in 1..16) {
                    store.midiChannel = parsed - 1
                }
            }
        })

        val tapModes = listOf("VIP (CC 56)", "Sanpera (Note 11)", "Both")
        val tapAdapter = ArrayAdapter(context, R.layout.item_spinner_dark, tapModes)
        tapAdapter.setDropDownViewResource(R.layout.item_spinner_dark)
        spinnerTapMode.adapter = tapAdapter
        spinnerTapMode.setSelection(store.tapTempoMode.coerceIn(0, 2))
        spinnerTapMode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                store.tapTempoMode = position
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        switchNoteOffMode.isChecked = store.useNoteOnZeroForOff
        switchNoteOffMode.setOnCheckedChangeListener { _, checked ->
            store.useNoteOnZeroForOff = checked
        }
    }

    private fun setupRawSender() {
        val types = listOf("PC", "CC", "Note On", "Note Off")
        val adapter = ArrayAdapter(context, R.layout.item_spinner_dark, types)
        adapter.setDropDownViewResource(R.layout.item_spinner_dark)
        spinnerRawType.adapter = adapter

        spinnerRawType.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val isPc = position == 0
                etRawData2.visibility = if (isPc) View.GONE else View.VISIBLE
                etRawData1.hint = when (position) {
                    0 -> "Prog"
                    1 -> "CC #"
                    else -> "Note"
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        btnRawSend.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            val ch = store.midiChannel
            val d1 = etRawData1.text.toString().toIntOrNull()?.coerceIn(0, 127) ?: 0
            val d2 = etRawData2.text.toString().toIntOrNull()?.coerceIn(0, 127) ?: 0

            when (spinnerRawType.selectedItemPosition) {
                0 -> midi.send(VypyrMidiProtocol.programChange(ch, d1), "Manual PC $d1")
                1 -> midi.send(VypyrMidiProtocol.controlChange(ch, d1, d2), "Manual CC $d1 = $d2")
                2 -> midi.send(VypyrMidiProtocol.noteOn(ch, d1, d2), "Manual NoteOn $d1 v$d2")
                3 -> midi.send(VypyrMidiProtocol.noteOff(ch, d1, store.useNoteOnZeroForOff), "Manual NoteOff $d1")
            }
        }
    }

    fun appendLog(type: VypyrMidiManager.LogType, message: String) {
        if (logLineCount > 220) {
            tvLog.text = ""
            logLineCount = 0
        }
        val ts = timeFormat.format(Date())
        val prefix = when (type) {
            VypyrMidiManager.LogType.TX -> "TX"
            VypyrMidiManager.LogType.RX -> "RX"
            VypyrMidiManager.LogType.INFO -> "SYS"
            VypyrMidiManager.LogType.ERROR -> "ERR"
        }
        val color = when (type) {
            VypyrMidiManager.LogType.TX -> Color.parseColor("#F59E0B")
            VypyrMidiManager.LogType.RX -> Color.parseColor("#38BDF8")
            VypyrMidiManager.LogType.INFO -> Color.parseColor("#9CA3AF")
            VypyrMidiManager.LogType.ERROR -> Color.parseColor("#EF4444")
        }

        val line = "[$ts] $prefix  $message\n"
        val span = SpannableString(line).apply {
            setSpan(
                ForegroundColorSpan(color),
                0,
                line.length,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        tvLog.append(span)
        logLineCount++
        scrollLog.post { scrollLog.fullScroll(ScrollView.FOCUS_DOWN) }
    }
}
