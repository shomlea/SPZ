package com.spzgroup.spz.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Small settings that don't need a database table, saved in SharedPreferences
class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("spz_settings", Context.MODE_PRIVATE)

    // The night filter is on by default
    private val _nightFilter = MutableStateFlow(prefs.getBoolean(KEY_NIGHT_FILTER, true))
    val nightFilter: StateFlow<Boolean> = _nightFilter.asStateFlow()

    fun setNightFilter(on: Boolean) {
        prefs.edit().putBoolean(KEY_NIGHT_FILTER, on).apply()
        _nightFilter.value = on
    }

    private companion object {
        const val KEY_NIGHT_FILTER = "night_filter"
    }
}