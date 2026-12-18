package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.i18n.AppLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.enocDataStore: DataStore<Preferences> by preferencesDataStore(name = "enoc_local_prefs")

data class LocalPreferences(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val language: AppLanguage = AppLanguage.ES,
    val biometricLockEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val localWikipediaEnabled: Boolean = true,
)

class PreferencesManager(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val langKey = stringPreferencesKey("language")
    private val biometricKey = booleanPreferencesKey("biometric_lock")
    private val notificationsKey = booleanPreferencesKey("notifications_enabled")
    private val localWikiKey = booleanPreferencesKey("local_wikipedia_enabled")

    val preferencesFlow: Flow<LocalPreferences> = context.enocDataStore.data.map { prefs ->
        val theme = ThemeMode.entries.firstOrNull { it.name == prefs[themeKey] } ?: ThemeMode.AUTO
        val lang = AppLanguage.entries.firstOrNull { it.name == prefs[langKey] } ?: AppLanguage.ES
        LocalPreferences(
            themeMode = theme,
            language = lang,
            biometricLockEnabled = prefs[biometricKey] ?: false,
            notificationsEnabled = prefs[notificationsKey] ?: true,
            localWikipediaEnabled = prefs[localWikiKey] ?: true,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.enocDataStore.edit { it[themeKey] = mode.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.enocDataStore.edit { it[langKey] = language.name }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.enocDataStore.edit { it[biometricKey] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.enocDataStore.edit { it[notificationsKey] = enabled }
    }

    suspend fun setLocalWikipediaEnabled(enabled: Boolean) {
        context.enocDataStore.edit { it[localWikiKey] = enabled }
    }
}
