package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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

enum class RevisionFrequency(val label: String, val subtitle: String) {
    DAILY("Daily", "Best for continuous retention"),
    EVERY_TWO_DAYS("Every 2 Days", "Lighter steady pace"),
    BEFORE_EXAMS("Intensive", "Front-loads weak topics before tests")
}

private val Context.cognivaDataStore: DataStore<Preferences> by preferencesDataStore(name = "cogniva_preferences")

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DAILY_REVIEW_GOAL = intPreferencesKey("daily_review_goal")
        val REVISION_FREQUENCY = stringPreferencesKey("revision_frequency")
        fun onboardingCompleted(userId: String) = booleanPreferencesKey("onboarding_completed_$userId")
    }

    val themeMode: Flow<AppThemeMode> = context.cognivaDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.AUTO
    }

    val dailyReviewGoal: Flow<Int> = context.cognivaDataStore.data.map { prefs ->
        (prefs[Keys.DAILY_REVIEW_GOAL] ?: 5).coerceIn(3, 25)
    }

    val revisionFrequency: Flow<RevisionFrequency> = context.cognivaDataStore.data.map { prefs ->
        val raw = prefs[Keys.REVISION_FREQUENCY]
        RevisionFrequency.entries.firstOrNull { it.name == raw } ?: RevisionFrequency.DAILY
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.cognivaDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setDailyReviewGoal(goal: Int) {
        context.cognivaDataStore.edit { prefs ->
            prefs[Keys.DAILY_REVIEW_GOAL] = goal.coerceIn(3, 25)
        }
    }

    suspend fun setRevisionFrequency(frequency: RevisionFrequency) {
        context.cognivaDataStore.edit { prefs ->
            prefs[Keys.REVISION_FREQUENCY] = frequency.name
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
