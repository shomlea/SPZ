package com.spzgroup.spz.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Small settings that don't need a database table, saved in SharedPreferences
class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("spz_settings", Context.MODE_PRIVATE)

    // --- Night filter ---

    // On by default
    private val _nightFilter = MutableStateFlow(prefs.getBoolean(KEY_NIGHT_FILTER, true))
    val nightFilter: StateFlow<Boolean> = _nightFilter.asStateFlow()

    // How strong the filter is, from 0 (nothing) to 1 (strongest)
    private val _nightIntensity = MutableStateFlow(prefs.getFloat(KEY_NIGHT_INTENSITY, 0.5f))
    val nightIntensity: StateFlow<Float> = _nightIntensity.asStateFlow()

    // Shows the filter right now, even during the day, while the settings sheet is open.
    // Not saved: it only lasts while the sheet is on screen.
    private val _nightPreview = MutableStateFlow(false)
    val nightPreview: StateFlow<Boolean> = _nightPreview.asStateFlow()

    fun setNightFilter(on: Boolean) {
        prefs.edit().putBoolean(KEY_NIGHT_FILTER, on).apply()
        _nightFilter.value = on
    }

    fun setNightIntensity(value: Float) {
        val intensity = value.coerceIn(0f, 1f)
        prefs.edit().putFloat(KEY_NIGHT_INTENSITY, intensity).apply()
        _nightIntensity.value = intensity
    }

    fun setNightPreview(on: Boolean) {
        _nightPreview.value = on
    }

    // --- Audiobooks ---

    // 1.0 = normal speed
    private val _playbackSpeed = MutableStateFlow(prefs.getFloat(KEY_PLAYBACK_SPEED, 1f))
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    fun setPlaybackSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_PLAYBACK_SPEED, speed).apply()
        _playbackSpeed.value = speed
    }

    // --- Focus mode: the last choices on the Home card ---

    private val _focusMode = MutableStateFlow(prefs.getString(KEY_FOCUS_MODE, "READING") ?: "READING")
    val focusMode: StateFlow<String> = _focusMode.asStateFlow()

    private val _focusMinutes = MutableStateFlow(prefs.getInt(KEY_FOCUS_MINUTES, 25))
    val focusMinutes: StateFlow<Int> = _focusMinutes.asStateFlow()

    fun setFocusMode(mode: String) {
        prefs.edit().putString(KEY_FOCUS_MODE, mode).apply()
        _focusMode.value = mode
    }

    fun setFocusMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_FOCUS_MINUTES, minutes).apply()
        _focusMinutes.value = minutes
    }

    // --- PDF reader ---

    // Turns the screen sideways for landscape pages. Off by default.
    private val _autoRotatePdf = MutableStateFlow(prefs.getBoolean(KEY_AUTO_ROTATE_PDF, false))
    val autoRotatePdf: StateFlow<Boolean> = _autoRotatePdf.asStateFlow()

    fun setAutoRotatePdf(on: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_ROTATE_PDF, on).apply()
        _autoRotatePdf.value = on
    }

    private companion object {
        const val KEY_NIGHT_FILTER = "night_filter"
        const val KEY_NIGHT_INTENSITY = "night_intensity"
        const val KEY_PLAYBACK_SPEED = "playback_speed"
        const val KEY_FOCUS_MODE = "focus_mode"
        const val KEY_FOCUS_MINUTES = "focus_minutes"
        const val KEY_AUTO_ROTATE_PDF = "auto_rotate_pdf"
    }
}