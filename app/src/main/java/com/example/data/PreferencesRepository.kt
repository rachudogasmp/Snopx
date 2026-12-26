package com.example.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.snopxDataStore: DataStore<Preferences> by preferencesDataStore(name = "snopx_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val NICKNAME = stringPreferencesKey("nickname")
        val LANGUAGE = stringPreferencesKey("language_code")
        val PERFORMANCE = stringPreferencesKey("performance_profile")
        val REDUCE_ANIMATIONS = booleanPreferencesKey("reduce_animations")
        val AUTO_PIP = booleanPreferencesKey("auto_pip")
        val SPEAKER_DEFAULT = booleanPreferencesKey("speaker_default")
    }

    val preferencesFlow: Flow<AppPreferences> = context.snopxDataStore.data.map { prefs ->
        val storedId = prefs[Keys.DEVICE_ID] ?: ""
        val defaultName = buildDefaultNickname()
        AppPreferences(
            deviceId = storedId,
            nickname = prefs[Keys.NICKNAME]?.takeIf { it.isNotBlank() } ?: defaultName,
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE] ?: AppLanguage.SYSTEM.code),
            performanceProfile = PerformanceProfile.fromId(
                prefs[Keys.PERFORMANCE] ?: PerformanceProfile.BALANCED.id
            ),
            reduceAnimations = prefs[Keys.REDUCE_ANIMATIONS] ?: false,
            autoPip = prefs[Keys.AUTO_PIP] ?: true,
            speakerDefault = prefs[Keys.SPEAKER_DEFAULT] ?: true
        )
    }

    suspend fun ensureInitialized(): AppPreferences {
        val current = context.snopxDataStore.data.first()
        if (current[Keys.DEVICE_ID].isNullOrBlank()) {
            val newId = "SNX-${UUID.randomUUID().toString().take(6).uppercase()}"
            val defaultName = buildDefaultNickname()
            val isLikelyLowEnd = isLowRamDevice(context)
            context.snopxDataStore.edit { prefs ->
                prefs[Keys.DEVICE_ID] = newId
                if (prefs[Keys.NICKNAME].isNullOrBlank()) {
                    prefs[Keys.NICKNAME] = defaultName
                }
                if (prefs[Keys.PERFORMANCE].isNullOrBlank()) {
                    prefs[Keys.PERFORMANCE] = if (isLikelyLowEnd) {
                        PerformanceProfile.ULTRA_LITE.id
                    } else {
                        PerformanceProfile.BALANCED.id
                    }
                }
                if (prefs[Keys.REDUCE_ANIMATIONS] == null && isLikelyLowEnd) {
                    prefs[Keys.REDUCE_ANIMATIONS] = true
                }
            }
        }
        return preferencesFlow.first()
    }

    suspend fun setNickname(name: String) {
        val clean = name.trim().take(24)
        if (clean.isNotBlank()) {
            context.snopxDataStore.edit { it[Keys.NICKNAME] = clean }
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.snopxDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setPerformanceProfile(profile: PerformanceProfile) {
        context.snopxDataStore.edit { it[Keys.PERFORMANCE] = profile.id }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        context.snopxDataStore.edit { it[Keys.REDUCE_ANIMATIONS] = enabled }
    }

    suspend fun setAutoPip(enabled: Boolean) {
        context.snopxDataStore.edit { it[Keys.AUTO_PIP] = enabled }
    }

    suspend fun setSpeakerDefault(enabled: Boolean) {
        context.snopxDataStore.edit { it[Keys.SPEAKER_DEFAULT] = enabled }
    }

    private fun buildDefaultNickname(): String {
        val model = Build.MODEL?.trim()?.take(14)
        return if (!model.isNullOrBlank()) "SnOpX-$model" else "SnOpX-Player"
    }

    private fun isLowRamDevice(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        return am?.isLowRamDevice == true
    }
}
