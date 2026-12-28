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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.enocDataStore: DataStore<Preferences> by preferencesDataStore(name = "enoc_local_prefs")

enum class TriadOrchestrationMode(
    val labelEs: String,
    val shortLabelEs: String,
    val descriptionEs: String,
) {
    FAST(
        labelEs = "Rápido",
        shortLabelEs = "Rápido",
        descriptionEs = "1 nodo por rotación para mínima latencia y máximo ahorro de cuota gratuita.",
    ),
    BALANCED(
        labelEs = "Equilibrado",
        shortLabelEs = "Equilibrado",
        descriptionEs = "Órgano principal en tríada (A⇄B→C) + intercambio con 1 órgano par y la Esfera Local.",
    ),
    FULL_TRIAD(
        labelEs = "Tríada Completa",
        shortLabelEs = "3×3 Full",
        descriptionEs = "Múltiples órganos en tríada interna (A⇄B→C) + malla cruzada + Esfera Local 3×3.",
    ),
}

data class DriveBridgeConfig(
    val bridgeUrl: String = "",
    val bridgeToken: String = "",
    val autoSyncArtifacts: Boolean = true,
    val autoSyncTasks: Boolean = true,
) {
    val isConfigured: Boolean
        get() = bridgeUrl.trim().startsWith("https://script.google.com/") && bridgeToken.isNotBlank()
}

data class LocalPreferences(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val language: AppLanguage = AppLanguage.ES,
    val biometricLockEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val localWikipediaEnabled: Boolean = true,
    val triadOrchestrationMode: TriadOrchestrationMode = TriadOrchestrationMode.BALANCED,
    val driveBridgeUrl: String = "",
    val driveBridgeToken: String = "",
    val autoSyncArtifactsToDrive: Boolean = true,
    val autoSyncTasksToDrive: Boolean = true,
    val piiShieldEnabled: Boolean = true,
    val customLlmUrl: String = "",
    val customLlmModel: String = "",
    val customLlmApiKey: String = "",
    val customSearxngUrl: String = "",
) {
    val driveBridgeConfig: DriveBridgeConfig
        get() = DriveBridgeConfig(
            bridgeUrl = driveBridgeUrl,
            bridgeToken = driveBridgeToken,
            autoSyncArtifacts = autoSyncArtifactsToDrive,
            autoSyncTasks = autoSyncTasksToDrive,
        )
}

class PreferencesManager(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val langKey = stringPreferencesKey("language")
    private val biometricKey = booleanPreferencesKey("biometric_lock")
    private val notificationsKey = booleanPreferencesKey("notifications_enabled")
    private val localWikiKey = booleanPreferencesKey("local_wikipedia_enabled")
    private val triadModeKey = stringPreferencesKey("triad_orchestration_mode")
    private val driveBridgeUrlKey = stringPreferencesKey("drive_bridge_url")
    private val driveBridgeTokenKey = stringPreferencesKey("drive_bridge_token")
    private val autoSyncArtifactsKey = booleanPreferencesKey("auto_sync_artifacts_drive")
    private val autoSyncTasksKey = booleanPreferencesKey("auto_sync_tasks_drive")
    private val piiShieldKey = booleanPreferencesKey("pii_shield_enabled")
    private val customLlmUrlKey = stringPreferencesKey("custom_llm_url")
    private val customLlmModelKey = stringPreferencesKey("custom_llm_model")
    private val customLlmApiKeyKey = stringPreferencesKey("custom_llm_api_key")
    private val customSearxngUrlKey = stringPreferencesKey("custom_searxng_url")

    val preferencesFlow: Flow<LocalPreferences> = context.enocDataStore.data.map { prefs ->
        val theme = ThemeMode.entries.firstOrNull { it.name == prefs[themeKey] } ?: ThemeMode.AUTO
        val lang = AppLanguage.entries.firstOrNull { it.name == prefs[langKey] } ?: AppLanguage.ES
        val triadMode = TriadOrchestrationMode.entries.firstOrNull { it.name == prefs[triadModeKey] }
            ?: TriadOrchestrationMode.BALANCED
        LocalPreferences(
            themeMode = theme,
            language = lang,
            biometricLockEnabled = prefs[biometricKey] ?: false,
            notificationsEnabled = prefs[notificationsKey] ?: true,
            localWikipediaEnabled = prefs[localWikiKey] ?: true,
            triadOrchestrationMode = triadMode,
            driveBridgeUrl = prefs[driveBridgeUrlKey] ?: "",
            driveBridgeToken = prefs[driveBridgeTokenKey] ?: "",
            autoSyncArtifactsToDrive = prefs[autoSyncArtifactsKey] ?: true,
            autoSyncTasksToDrive = prefs[autoSyncTasksKey] ?: true,
            piiShieldEnabled = prefs[piiShieldKey] ?: true,
            customLlmUrl = prefs[customLlmUrlKey] ?: "",
            customLlmModel = prefs[customLlmModelKey] ?: "",
            customLlmApiKey = prefs[customLlmApiKeyKey] ?: "",
            customSearxngUrl = prefs[customSearxngUrlKey] ?: "",
        )
    }

    suspend fun readDriveBridgeConfig(): DriveBridgeConfig {
        return preferencesFlow.first().driveBridgeConfig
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

    suspend fun setTriadOrchestrationMode(mode: TriadOrchestrationMode) {
        context.enocDataStore.edit { it[triadModeKey] = mode.name }
    }

    suspend fun setDriveBridgeConfig(
        url: String,
        token: String,
        autoSyncArtifacts: Boolean,
        autoSyncTasks: Boolean,
    ) {
        context.enocDataStore.edit {
            it[driveBridgeUrlKey] = url.trim()
            it[driveBridgeTokenKey] = token.trim()
            it[autoSyncArtifactsKey] = autoSyncArtifacts
            it[autoSyncTasksKey] = autoSyncTasks
        }
    }

    suspend fun clearDriveBridgeConfig() {
        context.enocDataStore.edit {
            it[driveBridgeUrlKey] = ""
            it[driveBridgeTokenKey] = ""
        }
    }

    suspend fun setPiiShieldEnabled(enabled: Boolean) {
        context.enocDataStore.edit { it[piiShieldKey] = enabled }
    }

    suspend fun setCustomLlmConfig(url: String, model: String, apiKey: String) {
        context.enocDataStore.edit {
            it[customLlmUrlKey] = url.trim()
            it[customLlmModelKey] = model.trim()
            it[customLlmApiKeyKey] = apiKey.trim()
        }
    }

    suspend fun setCustomSearxngUrl(url: String) {
        context.enocDataStore.edit { it[customSearxngUrlKey] = url.trim() }
    }
}
