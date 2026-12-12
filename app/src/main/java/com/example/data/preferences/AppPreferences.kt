package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class AppThemeMode(val label: String) {
    AUTO("Auto"),
    LIGHT("Light"),
    DARK("Dark")
}

private val Context.cognivaDataStore: DataStore<Preferences> by preferencesDataStore(name = "cogniva_preferences")

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        fun onboardingCompleted(userId: String) = booleanPreferencesKey("onboarding_completed_$userId")
    }

    val themeMode: Flow<AppThemeMode> = context.cognivaDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.AUTO
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.cognivaDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun isOnboardingCompletedLocally(userId: String): Boolean {
        if (userId.isBlank()) return false
        return context.cognivaDataStore.data.first()[Keys.onboardingCompleted(userId)] ?: false
    }

    suspend fun setOnboardingCompletedLocally(userId: String, completed: Boolean) {
        if (userId.isBlank()) return
        context.cognivaDataStore.edit { prefs ->
            prefs[Keys.onboardingCompleted(userId)] = completed
        }
    }
}
