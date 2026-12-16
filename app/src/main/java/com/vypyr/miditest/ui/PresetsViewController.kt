package com.vypyr.miditest.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.vypyr.miditest.R
import com.vypyr.miditest.data.PresetStore
import com.vypyr.miditest.midi.VypyrMidiManager
import com.vypyr.miditest.midi.VypyrMidiProtocol

class PresetsViewController(
    private val context: Context,
    root: View,
    private val midi: VypyrMidiManager,
    private val store: PresetStore
) {
    private val viewActiveLed: View = root.findViewById(R.id.viewActivePresetLed)
    private val tvActiveMeta: TextView = root.findViewById(R.id.tvActivePresetMeta)
    private val tvActiveName: TextView = root.findViewById(R.id.tvActivePresetName)
    private val btnRenameActive: TextView = root.findViewById(R.id.btnRenameActive)

    private val btnBankPagePrev: TextView = root.findViewById(R.id.btnBankPagePrev)
    private val tvBankPageTitle: TextView = root.findViewById(R.id.tvBankPageTitle)
    private val btnBankPageNext: TextView = root.findViewById(R.id.btnBankPageNext)
    private val gridPresetPads: GridLayout = root.findViewById(R.id.gridPresetPads)

    private val btnPresetPrev: TextView = root.findViewById(R.id.btnPresetPrev)
    private val btnPresetNext: TextView = root.findViewById(R.id.btnPresetNext)

    private var activePreset: Int = store.lastActivePreset
    private var bankPage: Int = activePreset / 16 // 0..7 -> PC 0..127

    init {
        btnBankPagePrev.setOnClickListener {
            bankPage = if (bankPage > 0) bankPage - 1 else 7
            renderGrid()
        }
        btnBankPageNext.setOnClickListener {
            bankPage = if (bankPage < 7) bankPage + 1 else 0
            renderGrid()
        }

        btnPresetPrev.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            selectPreset(if (activePreset > 0) activePreset - 1 else 127, sendMidi = true)
        }
        btnPresetNext.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            selectPreset(if (activePreset < 127) activePreset + 1 else 0, sendMidi = true)
        }

        btnRenameActive.setOnClickListener {
            showRenameDialog(activePreset)
        }

        renderActiveBanner()
        renderGrid()
    }

    fun selectPreset(program: Int, sendMidi: Boolean) {
        val clamped = program.coerceIn(0, 127)
        activePreset = clamped
        store.lastActivePreset = clamped
        val targetPage = clamped / 16
        if (targetPage != bankPage) {
            bankPage = targetPage
        }

        if (sendMidi) {
            val ch = store.midiChannel
            val title = getDisplayName(clamped)
            midi.send(
                VypyrMidiProtocol.programChange(ch, clamped),
                "Preset $title (PC $clamped, Ch ${ch + 1})"
            )
        }

        renderActiveBanner()
        renderGrid()
    }

    fun onIncomingProgramChange(program: Int) {
        selectPreset(program, sendMidi = false)
    }

    private fun getDisplayName(program: Int): String {
        return store.getCustomName(program) ?: VypyrMidiProtocol.defaultPresetTitle(program)
    }

    private fun renderActiveBanner() {
        val color = VypyrMidiProtocol.presetColor(activePreset).hexColor
        viewActiveLed.background = UiHelpers.roundedBox(context, color, color, 0, 3)
        val defaultCode = VypyrMidiProtocol.defaultPresetTitle(activePreset)
        tvActiveMeta.text = String.format("ACTIVE PRESET • %s • PC %03d", defaultCode, activePreset)
        tvActiveName.text = getDisplayName(activePreset)
    }

    private fun renderGrid() {
        val startPc = bankPage * 16
        val endPc = startPc + 15
        val firstBank = startPc / 4
        val lastBank = endPc / 4
        val rangeLabel = if (lastBank < 26) {
            "BANKS ${('A'.code + firstBank).toChar()} – ${('A'.code + lastBank).toChar()}"
        } else {
            "BANKS ${firstBank + 1} – ${lastBank + 1}"
        }
        tvBankPageTitle.text = "$rangeLabel  (PC $startPc–$endPc)"

        gridPresetPads.removeAllViews()
        val marginPx = UiHelpers.dp(context, 4)

        for (i in 0 until 16) {
            val pc = startPc + i
            val isSelected = pc == activePreset
            val ledColor = VypyrMidiProtocol.presetColor(pc).hexColor
            val defaultLabel = VypyrMidiProtocol.defaultPresetTitle(pc)
            val customName = store.getCustomName(pc)

            val pad = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val padPx = UiHelpers.dp(context, 6)
                setPadding(padPx, padPx, padPx, padPx)
                background = if (isSelected) {
                    UiHelpers.roundedBox(
                        context,
                        fillColor = Color.parseColor("#242836"),
                        strokeColor = ledColor,
                        strokeDp = 2,
                        radiusDp = 12
                    )
                } else {
                    UiHelpers.roundedBox(
                        context,
                        fillColor = Color.parseColor("#161820"),
                        strokeColor = Color.parseColor("#2B2F3D"),
                        strokeDp = 1,
                        radiusDp = 12
                    )
                }

                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    selectPreset(pc, sendMidi = true)
                }
                setOnLongClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    showRenameDialog(pc)
                    true
                }
            }

            // Color LED indicator strip at top of pad
            val ledBar = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    UiHelpers.dp(context, 28),
                    UiHelpers.dp(context, 4)
                ).apply {
                    bottomMargin = UiHelpers.dp(context, 6)
                }
                background = UiHelpers.roundedBox(context, ledColor, ledColor, 0, 2)
                alpha = if (isSelected) 1.0f else 0.55f
            }

            val tvTitle = TextView(context).apply {
                text = customName ?: defaultLabel
                textSize = if (customName != null) 12f else 13f
                setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#D1D5DB"))
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                if (isSelected) {
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
            }

            val tvPc = TextView(context).apply {
                text = if (customName != null) "$defaultLabel • $pc" else "PC $pc"
                textSize = 10f
                setTextColor(Color.parseColor("#6B7280"))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = UiHelpers.dp(context, 3)
                }
            }

            pad.addView(ledBar)
            pad.addView(tvTitle)
            pad.addView(tvPc)

            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = 0
                columnSpec = GridLayout.spec(i % 4, 1f)
                rowSpec = GridLayout.spec(i / 4, 1f)
                setMargins(marginPx, marginPx, marginPx, marginPx)
            }
            pad.layoutParams = params
            gridPresetPads.addView(pad)
        }
    }

    private fun showRenameDialog(program: Int) {
        val defaultName = VypyrMidiProtocol.defaultPresetTitle(program)
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            hint = "e.g. Clean Chorus, Metal Rhythm"
            setText(store.getCustomName(program) ?: "")
            setSelection(text.length)
            val pad = UiHelpers.dp(context, 16)
            setPadding(pad, pad, pad, pad)
        }

        AlertDialog.Builder(context)
            .setTitle("Rename Preset $defaultName (PC $program)")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                store.setCustomName(program, input.text.toString())
                renderActiveBanner()
                renderGrid()
            }
            .setNeutralButton("Reset Default") { _, _ ->
                store.setCustomName(program, null)
                renderActiveBanner()
                renderGrid()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
