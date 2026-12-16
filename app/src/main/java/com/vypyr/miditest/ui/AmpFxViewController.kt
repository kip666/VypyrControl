package com.vypyr.miditest.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import com.vypyr.miditest.R
import com.vypyr.miditest.data.PresetStore
import com.vypyr.miditest.midi.VypyrMidiManager
import com.vypyr.miditest.midi.VypyrMidiProtocol

class AmpFxViewController(
    private val context: Context,
    root: View,
    private val midi: VypyrMidiManager,
    private val store: PresetStore,
    private val onSliderSent: (cc: Int, value: Int) -> Unit
) {
    private data class SliderBinding(
        val cc: Int,
        val label: String,
        val seekBar: SeekBar,
        val valueView: TextView
    )

    private val btnChanGreen: TextView = root.findViewById(R.id.btnChanGreen)
    private val btnChanAmber: TextView = root.findViewById(R.id.btnChanAmber)
    private val btnChanRed: TextView = root.findViewById(R.id.btnChanRed)
    private val gridAmpModels: GridLayout = root.findViewById(R.id.gridAmpModels)
    private val containerToneSliders: LinearLayout = root.findViewById(R.id.containerToneSliders)
    private val containerFxSliders: LinearLayout = root.findViewById(R.id.containerFxSliders)
    private val spinnerStompModel: Spinner = root.findViewById(R.id.spinnerStompModel)
    private val switchWahEnable: SwitchCompat = root.findViewById(R.id.switchWahEnable)

    private val ampButtons = mutableMapOf<Int, TextView>()
    private val sliderBindings = mutableMapOf<Int, SliderBinding>()
    private var selectedAmpModel: Int = -1
    private var selectedChannel: Int = -1
    private var suppressStompSpinner: Boolean = true
    private var suppressWahSwitch: Boolean = false

    init {
        setupChannelButtons()
        setupAmpGrid()
        setupSliders()
        setupStompboxControls()
    }

    private fun setupChannelButtons() {
        val channels = listOf(
            Triple(2, btnChanGreen, Color.parseColor("#22C55E")),
            Triple(1, btnChanAmber, Color.parseColor("#F59E0B")),
            Triple(0, btnChanRed, Color.parseColor("#EF4444"))
        )

        channels.forEach { (ccVal, view, _) ->
            view.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                selectedChannel = ccVal
                renderChannelSelection()
                val label = when (ccVal) {
                    2 -> "Green Clean"
                    1 -> "Amber Crunch"
                    else -> "Red Lead"
                }
                midi.send(
                    VypyrMidiProtocol.controlChange(store.midiChannel, VypyrMidiProtocol.CC_AMP_CHANNEL, ccVal),
                    "Amp Channel: $label"
                )
            }
        }
        renderChannelSelection()
    }

    private fun renderChannelSelection() {
        val channels = listOf(
            Triple(2, btnChanGreen, Color.parseColor("#22C55E")),
            Triple(1, btnChanAmber, Color.parseColor("#F59E0B")),
            Triple(0, btnChanRed, Color.parseColor("#EF4444"))
        )
        channels.forEach { (ccVal, view, accent) ->
            val active = ccVal == selectedChannel
            view.background = UiHelpers.roundedBox(
                context,
                fillColor = if (active) Color.parseColor("#262A38") else Color.parseColor("#1E212B"),
                strokeColor = if (active) accent else Color.parseColor("#2B2F3D"),
                strokeDp = if (active) 2 else 1,
                radiusDp = 10
            )
            view.setTextColor(if (active) accent else Color.parseColor("#9CA3AF"))
        }
    }

    private fun setupAmpGrid() {
        gridAmpModels.removeAllViews()
        ampButtons.clear()
        val marginPx = UiHelpers.dp(context, 4)

        VypyrMidiProtocol.AMP_MODELS.forEachIndexed { idx, model ->
            val btn = TextView(context).apply {
                text = model.name
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#D1D5DB"))
                val vPad = UiHelpers.dp(context, 10)
                val hPad = UiHelpers.dp(context, 6)
                setPadding(hPad, vPad, hPad, vPad)
                background = UiHelpers.roundedBox(
                    context,
                    fillColor = Color.parseColor("#1E212B"),
                    strokeColor = Color.parseColor("#2B2F3D"),
                    strokeDp = 1,
                    radiusDp = 10
                )
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    selectedAmpModel = model.value
                    renderAmpSelection()
                    midi.send(
                        VypyrMidiProtocol.controlChange(store.midiChannel, VypyrMidiProtocol.CC_AMP_MODEL, model.value),
                        "Amp Model: ${model.name}"
                    )
                }
            }

            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(idx % 3, 1f)
                rowSpec = GridLayout.spec(idx / 3)
                setMargins(marginPx, marginPx, marginPx, marginPx)
            }
            btn.layoutParams = params
            gridAmpModels.addView(btn)
            ampButtons[model.value] = btn
        }
    }

    private fun renderAmpSelection() {
        ampButtons.forEach { (value, view) ->
            val active = value == selectedAmpModel
            view.background = UiHelpers.roundedBox(
                context,
                fillColor = if (active) Color.parseColor("#2A1D22") else Color.parseColor("#1E212B"),
                strokeColor = if (active) Color.parseColor("#EF4444") else Color.parseColor("#2B2F3D"),
                strokeDp = if (active) 2 else 1,
                radiusDp = 10
            )
            view.setTextColor(if (active) Color.WHITE else Color.parseColor("#D1D5DB"))
        }
    }

    fun onAmpProfileChanged() {
        rebuildToneSliders()
    }

    fun syncSliderValue(cc: Int, value: Int) {
        val clamped = value.coerceIn(0, 127)
        sliderBindings[cc]?.let { binding ->
            binding.seekBar.progress = clamped
            binding.valueView.text = clamped.toString()
        }
    }

    private fun setupSliders() {
        rebuildToneSliders()

        val fxSpecs = listOf(
            Triple(VypyrMidiProtocol.CC_WAH_EXPR, "Wah / Expression", Color.parseColor("#38BDF8")),
            Triple(VypyrMidiProtocol.CC_DELAY_LEVEL, "Delay Level", Color.parseColor("#38BDF8")),
            Triple(VypyrMidiProtocol.CC_DELAY_FEEDBACK, "Delay Feedback", Color.parseColor("#38BDF8")),
            Triple(VypyrMidiProtocol.CC_REVERB_LEVEL, "Reverb Level", Color.parseColor("#22C55E"))
        )

        fxSpecs.forEach { (cc, label, tint) ->
            addSliderRow(containerFxSliders, cc, label, tint, 0)
        }
    }

    private fun rebuildToneSliders() {
        val preserved = sliderBindings.mapValues { it.value.seekBar.progress }
        containerToneSliders.removeAllViews()
        listOf(
            VypyrMidiProtocol.CC_PRE_GAIN,
            VypyrMidiProtocol.CC_LOW,
            VypyrMidiProtocol.CC_MID,
            VypyrMidiProtocol.CC_HIGH,
            VypyrMidiProtocol.CC_POST_GAIN,
            VypyrMidiProtocol.CC_GEN1_POST_GAIN,
            VypyrMidiProtocol.CC_GEN1_VOLUME
        ).forEach { sliderBindings.remove(it) }

        val toneSpecs = mutableListOf(
            Triple(VypyrMidiProtocol.CC_PRE_GAIN, "Pre-Gain (CC 16)", Color.parseColor("#EF4444")),
            Triple(VypyrMidiProtocol.CC_LOW, "Low (CC 17)", Color.parseColor("#F59E0B")),
            Triple(VypyrMidiProtocol.CC_MID, "Mid (CC 18)", Color.parseColor("#F59E0B")),
            Triple(VypyrMidiProtocol.CC_HIGH, "High (CC 19)", Color.parseColor("#F59E0B"))
        )

        if (store.ampProfile == VypyrMidiProtocol.AmpProfile.GEN1_MIDI) {
            toneSpecs.add(Triple(VypyrMidiProtocol.CC_GEN1_POST_GAIN, "Post-Gain (CC 22)", Color.parseColor("#EF4444")))
            toneSpecs.add(Triple(VypyrMidiProtocol.CC_GEN1_VOLUME, "Volume Pedal (CC 7)", Color.parseColor("#22C55E")))
        } else {
            toneSpecs.add(Triple(VypyrMidiProtocol.CC_POST_GAIN, "Post-Gain (CC 20)", Color.parseColor("#22C55E")))
        }

        toneSpecs.forEach { (cc, label, tint) ->
            val defaultVal = if (cc == VypyrMidiProtocol.CC_POST_GAIN || cc == VypyrMidiProtocol.CC_GEN1_VOLUME) 127 else 64
            addSliderRow(containerToneSliders, cc, label, tint, preserved[cc] ?: defaultVal)
        }
    }

    private fun addSliderRow(
        container: LinearLayout,
        cc: Int,
        label: String,
        tintColor: Int,
        initialValue: Int
    ) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val topPx = UiHelpers.dp(context, 8)
            setPadding(0, topPx, 0, 0)
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val tvLabel = TextView(context).apply {
            text = label
            textSize = 13f
            setTextColor(Color.parseColor("#E5E7EB"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val tvValue = TextView(context).apply {
            text = initialValue.toString()
            textSize = 12f
            setTextColor(tintColor)
            typeface = android.graphics.Typeface.MONOSPACE
        }

        header.addView(tvLabel)
        header.addView(tvValue)

        val seekBar = SeekBar(context).apply {
            max = 127
            progress = initialValue
            progressTintList = ColorStateList.valueOf(tintColor)
            thumbTintList = ColorStateList.valueOf(tintColor)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2B2F3D"))
        }

        var lastSentMs = 0L
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                tvValue.text = progress.toString()
                if (!fromUser) return
                val now = SystemClock.elapsedRealtime()
                if (now - lastSentMs >= 25L) {
                    lastSentMs = now
                    midi.send(
                        VypyrMidiProtocol.controlChange(store.midiChannel, cc, progress),
                        "$label = $progress"
                    )
                    onSliderSent(cc, progress)
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) = Unit

            override fun onStopTrackingTouch(sb: SeekBar?) {
                val value = sb?.progress ?: return
                midi.send(
                    VypyrMidiProtocol.controlChange(store.midiChannel, cc, value),
                    "$label = $value"
                )
                onSliderSent(cc, value)
            }
        })

        row.addView(header)
        row.addView(seekBar)
        container.addView(row)

        sliderBindings[cc] = SliderBinding(cc, label, seekBar, tvValue)
    }

    private fun setupStompboxControls() {
        val names = VypyrMidiProtocol.STOMP_MODELS.map { it.name }
        val adapter = ArrayAdapter(context, R.layout.item_spinner_dark, names)
        adapter.setDropDownViewResource(R.layout.item_spinner_dark)
        spinnerStompModel.adapter = adapter

        spinnerStompModel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressStompSpinner) {
                    suppressStompSpinner = false
                    return
                }
                val model = VypyrMidiProtocol.STOMP_MODELS[position]
                midi.send(
                    VypyrMidiProtocol.controlChange(store.midiChannel, VypyrMidiProtocol.CC_STOMP_MODEL, model.value),
                    "Stompbox: ${model.name}"
                )
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        switchWahEnable.setOnCheckedChangeListener { _, checked ->
            if (suppressWahSwitch) return@setOnCheckedChangeListener
            val value = if (checked) 127 else 0
            midi.send(
                VypyrMidiProtocol.controlChange(store.midiChannel, VypyrMidiProtocol.CC_WAH_SWITCH, value),
                "Wah / Pitch ${if (checked) "ON" else "OFF"}"
            )
        }
    }

    fun onIncomingControlChange(cc: Int, value: Int) {
        val clamped = value.coerceIn(0, 127)
        when (cc) {
            VypyrMidiProtocol.CC_AMP_MODEL -> {
                selectedAmpModel = clamped
                renderAmpSelection()
            }
            VypyrMidiProtocol.CC_AMP_CHANNEL -> {
                selectedChannel = clamped
                renderChannelSelection()
            }
            VypyrMidiProtocol.CC_STOMP_MODEL -> {
                val idx = VypyrMidiProtocol.STOMP_MODELS.indexOfFirst { it.value == clamped }
                if (idx >= 0 && spinnerStompModel.selectedItemPosition != idx) {
                    suppressStompSpinner = true
                    spinnerStompModel.setSelection(idx)
                }
            }
            VypyrMidiProtocol.CC_WAH_SWITCH -> {
                suppressWahSwitch = true
                switchWahEnable.isChecked = clamped >= 64
                suppressWahSwitch = false
            }
            else -> {
                sliderBindings[cc]?.let { binding ->
                    binding.seekBar.progress = clamped
                    binding.valueView.text = clamped.toString()
                }
            }
        }
    }
}
