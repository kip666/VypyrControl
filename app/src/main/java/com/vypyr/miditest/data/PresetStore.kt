package com.vypyr.miditest.data

import android.content.Context
import com.vypyr.miditest.midi.VypyrMidiProtocol

class PresetStore(context: Context) {

    private val prefs = context.getSharedPreferences("vypyr_control_prefs", Context.MODE_PRIVATE)

    fun getCustomName(program: Int): String? {
        return prefs.getString("preset_name_$program", null)?.takeIf { it.isNotBlank() }
    }

    fun setCustomName(program: Int, name: String?) {
        val editor = prefs.edit()
        if (name.isNullOrBlank()) {
            editor.remove("preset_name_$program")
        } else {
            editor.putString("preset_name_$program", name.trim())
        }
        editor.apply()
    }

    var ampProfile: VypyrMidiProtocol.AmpProfile
        get() = VypyrMidiProtocol.AmpProfile.fromId(prefs.getInt("amp_profile", 0))
        set(value) = prefs.edit().putInt("amp_profile", value.id).apply()

    var midiChannel: Int
        get() = prefs.getInt("midi_channel", 0).coerceIn(0, 15)
        set(value) = prefs.edit().putInt("midi_channel", value.coerceIn(0, 15)).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean("keep_screen_on", true)
        set(value) = prefs.edit().putBoolean("keep_screen_on", value).apply()

    var looperCountInSec: Int
        get() = prefs.getInt("looper_count_in", 0)
        set(value) = prefs.edit().putInt("looper_count_in", value).apply()

    var looperClearHoldMs: Long
        get() = prefs.getLong("looper_clear_hold_ms", 1800L)
        set(value) = prefs.edit().putLong("looper_clear_hold_ms", value).apply()

    // 0 = CC 56 (VIP/X), 1 = Note 11 (Sanpera/Gen1), 2 = Both
    var tapTempoMode: Int
        get() = prefs.getInt("tap_tempo_mode", 2)
        set(value) = prefs.edit().putInt("tap_tempo_mode", value).apply()

    var useNoteOnZeroForOff: Boolean
        get() = prefs.getBoolean("use_note_on_zero_off", false)
        set(value) = prefs.edit().putBoolean("use_note_on_zero_off", value).apply()

    var lastActivePreset: Int
        get() = prefs.getInt("last_active_preset", 0).coerceIn(0, 127)
        set(value) = prefs.edit().putInt("last_active_preset", value.coerceIn(0, 127)).apply()
}
