package com.example.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    AUTO("Auto (System)"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw?.uppercase() } ?: AUTO
    }
}

object ThemePreferences {
    private const val PREFS_NAME = "wifast_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    private val _themeMode = MutableStateFlow<ThemeMode?>(null)

    fun observeThemeMode(context: Context): StateFlow<ThemeMode> {
        if (_themeMode.value == null) {
            _themeMode.value = getThemeMode(context)
        }
        @Suppress("UNCHECKED_CAST")
        return _themeMode.asStateFlow() as StateFlow<ThemeMode>
    }

    fun getThemeMode(context: Context): ThemeMode {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ThemeMode.fromRaw(prefs.getString(KEY_THEME_MODE, ThemeMode.AUTO.name))
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
        _themeMode.value = mode
    }
}
