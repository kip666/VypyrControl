package com.vypyr.miditest.midi

object VypyrMidiProtocol {

    // Status bytes (base channel 0; OR with channel 0..15)
    const val STATUS_NOTE_OFF = 0x80
    const val STATUS_NOTE_ON = 0x90
    const val STATUS_CONTROL_CHANGE = 0xB0
    const val STATUS_PROGRAM_CHANGE = 0xC0

    // Looper Notes (Sanpera / PySanpera)
    const val NOTE_LOOPER_REC_PLAY = 0x00
    const val NOTE_LOOPER_STOP_RESET = 0x02

    // Utility Notes
    const val NOTE_TAP_TEMPO = 0x0B // 11
    const val NOTE_TUNER = 0x15     // 21

    // Control Changes (Vypyr VIP / X / Gen 1)
    const val CC_WAH_SWITCH = 5
    const val CC_WAH_EXPR = 6
    const val CC_GEN1_VOLUME = 7
    const val CC_AMP_MODEL = 8
    const val CC_STOMP_MODEL = 10
    const val CC_AMP_CHANNEL = 12
    const val CC_PRE_GAIN = 16
    const val CC_LOW = 17
    const val CC_MID = 18
    const val CC_HIGH = 19
    const val CC_POST_GAIN = 20
    const val CC_DELAY_FEEDBACK = 21
    const val CC_GEN1_POST_GAIN = 22
    const val CC_DELAY_LEVEL = 23
    const val CC_REVERB_LEVEL = 31
    const val CC_TAP_TEMPO = 56

    const val LOOPER_MAX_SECONDS = 30.0f

    enum class AmpProfile(
        val id: Int,
        val displayName: String,
        val liveLevelCc: Int,
        val liveLevelLabel: String
    ) {
        VIP(0, "Vypyr VIP (1 / 2 / 3)", CC_POST_GAIN, "Post-Gain (CC 20)"),
        X_SERIES(1, "Vypyr X (X1 / X2 / X3)", CC_POST_GAIN, "Post-Gain (CC 20)"),
        GEN1_MIDI(2, "Vypyr Gen 1 (MIDI Adapter)", CC_GEN1_VOLUME, "Volume (CC 7)");

        companion object {
            fun fromId(id: Int): AmpProfile = entries.firstOrNull { it.id == id } ?: VIP
        }
    }

    enum class PresetColor(val label: String, val hexColor: Int) {
        RED("RED", 0xFFEF4444.toInt()),
        ORANGE("ORG", 0xFFF97316.toInt()),
        YELLOW("YEL", 0xFFEAB308.toInt()),
        GREEN("GRN", 0xFF22C55E.toInt())
    }

    data class NamedValue(val name: String, val value: Int)

    val AMP_MODELS = listOf(
        NamedValue("Butcher", 1),
        NamedValue("Classic", 2),
        NamedValue("XXX", 3),
        NamedValue("6534", 4),
        NamedValue("6505", 5),
        NamedValue("Budda", 6),
        NamedValue("Twin", 7),
        NamedValue("Trace Acs", 8),
        NamedValue("Ecoustic", 9),
        NamedValue("Trace Bass", 10),
        NamedValue("Peavey Bass", 11),
        NamedValue("British", 12)
    )

    val STOMP_MODELS = listOf(
        NamedValue("Bypass", 10),
        NamedValue("Tube Screamer", 6),
        NamedValue("Boost", 7),
        NamedValue("Compressor", 11),
        NamedValue("Wah", 22),
        NamedValue("Chorus", 12),
        NamedValue("Flanger", 16),
        NamedValue("Phaser", 15),
        NamedValue("Tremolo", 13),
        NamedValue("Rotary", 14),
        NamedValue("Vibrato", 1),
        NamedValue("U-Vibe", 3),
        NamedValue("Slapback", 4),
        NamedValue("Octaver", 19),
        NamedValue("Pitch Shifter", 20),
        NamedValue("MOG", 18),
        NamedValue("Acoustic Sim", 8),
        NamedValue("Bass Sim", 9),
        NamedValue("Synth", 5),
        NamedValue("Slicer", 2),
        NamedValue("Ring Mod", 0),
        NamedValue("Reverse", 17),
        NamedValue("Env Filter", 21)
    )

    fun defaultPresetTitle(program: Int): String {
        val bankIndex = program / 4
        val colorIndex = program % 4
        val color = PresetColor.entries[colorIndex]
        val bankLabel = if (bankIndex < 26) {
            ('A'.code + bankIndex).toChar().toString()
        } else {
            "B${bankIndex + 1}"
        }
        return "$bankLabel-${color.label}"
    }

    fun presetColor(program: Int): PresetColor {
        return PresetColor.entries[program % 4]
    }

    fun programChange(channel: Int, program: Int): ByteArray {
        val status = (STATUS_PROGRAM_CHANGE or (channel and 0x0F)).toByte()
        return byteArrayOf(status, (program and 0x7F).toByte())
    }

    fun controlChange(channel: Int, cc: Int, value: Int): ByteArray {
        val status = (STATUS_CONTROL_CHANGE or (channel and 0x0F)).toByte()
        return byteArrayOf(status, (cc and 0x7F).toByte(), (value and 0x7F).toByte())
    }

    fun noteOn(channel: Int, note: Int, velocity: Int = 127): ByteArray {
        val status = (STATUS_NOTE_ON or (channel and 0x0F)).toByte()
        return byteArrayOf(status, (note and 0x7F).toByte(), (velocity and 0x7F).toByte())
    }

    fun noteOff(channel: Int, note: Int, useZeroVelNoteOn: Boolean = false): ByteArray {
        val base = if (useZeroVelNoteOn) STATUS_NOTE_ON else STATUS_NOTE_OFF
        val status = (base or (channel and 0x0F)).toByte()
        return byteArrayOf(status, (note and 0x7F).toByte(), 0x00)
    }

    fun toHex(bytes: ByteArray, offset: Int = 0, count: Int = bytes.size): String {
        return (offset until offset + count).joinToString(" ") { idx ->
            String.format("%02X", bytes[idx].toInt() and 0xFF)
        }
    }
}
