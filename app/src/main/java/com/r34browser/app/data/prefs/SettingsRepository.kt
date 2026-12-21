package com.r34browser.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.r34browser.app.BuildConfig
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.LayoutMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "r34_settings")

private val DEFAULT_USER_ID: String = BuildConfig.DEFAULT_R34_USER_ID
private val DEFAULT_API_KEY: String = BuildConfig.DEFAULT_R34_API_KEY

data class AppSettings(
    val userId: String = DEFAULT_USER_ID,
    val apiKey: String = DEFAULT_API_KEY,
    val blacklist: List<String> = listOf("ai_generated", "scat", "gore"),
    val gridColumns: Int = 2,
    val layoutMode: LayoutMode = LayoutMode.GRID,
    val dataSaver: Boolean = true,
    val autoPlayVideos: Boolean = true,
    val muteVideosByDefault: Boolean = false,
    val recordHistory: Boolean = true,
    val biometricLock: Boolean = false,
    val privacyScreen: Boolean = false,
    val hideFromGallery: Boolean = false,
    val discreetIcon: Boolean = false,
    val accentTheme: AccentTheme = AccentTheme.MINT,
    val pureAmoledBlack: Boolean = false,
    val defaultMinScore: Int = 0
) {
    val hasApiCredentials: Boolean
        get() = userId.isNotBlank() && apiKey.isNotBlank()
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val USER_ID = stringPreferencesKey("user_id")
        val API_KEY = stringPreferencesKey("api_key")
        val BLACKLIST = stringPreferencesKey("blacklist")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val AUTO_PLAY_VIDEOS = booleanPreferencesKey("auto_play_videos")
        val MUTE_VIDEOS = booleanPreferencesKey("mute_videos")
        val RECORD_HISTORY = booleanPreferencesKey("record_history")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val PRIVACY_SCREEN = booleanPreferencesKey("privacy_screen")
        val HIDE_FROM_GALLERY = booleanPreferencesKey("hide_from_gallery")
        val DISCREET_ICON = booleanPreferencesKey("discreet_icon")
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val PURE_AMOLED = booleanPreferencesKey("pure_amoled")
        val DEFAULT_MIN_SCORE = intPreferencesKey("default_min_score")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val rawBlacklist = prefs[Keys.BLACKLIST]
        val blacklist = if (rawBlacklist == null) {
            listOf("ai_generated", "scat", "gore")
        } else {
            rawBlacklist.split(Regex("[\\s,]+")).map { it.trim() }.filter { it.isNotBlank() }
        }
        val layoutStr = prefs[Keys.LAYOUT_MODE] ?: LayoutMode.GRID.name
        val layoutMode = runCatching { LayoutMode.valueOf(layoutStr) }.getOrDefault(LayoutMode.GRID)
        val accentStr = prefs[Keys.ACCENT_THEME] ?: AccentTheme.MINT.name
        val accentTheme = runCatching { AccentTheme.valueOf(accentStr) }.getOrDefault(AccentTheme.MINT)

        AppSettings(
            userId = prefs[Keys.USER_ID] ?: DEFAULT_USER_ID,
            apiKey = prefs[Keys.API_KEY] ?: DEFAULT_API_KEY,
            blacklist = blacklist,
            gridColumns = (prefs[Keys.GRID_COLUMNS] ?: 2).coerceIn(2, 4),
            layoutMode = layoutMode,
            dataSaver = prefs[Keys.DATA_SAVER] ?: true,
            autoPlayVideos = prefs[Keys.AUTO_PLAY_VIDEOS] ?: true,
            muteVideosByDefault = prefs[Keys.MUTE_VIDEOS] ?: false,
            recordHistory = prefs[Keys.RECORD_HISTORY] ?: true,
            biometricLock = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            privacyScreen = prefs[Keys.PRIVACY_SCREEN] ?: false,
            hideFromGallery = prefs[Keys.HIDE_FROM_GALLERY] ?: false,
            discreetIcon = prefs[Keys.DISCREET_ICON] ?: false,
            accentTheme = accentTheme,
            pureAmoledBlack = prefs[Keys.PURE_AMOLED] ?: false,
            defaultMinScore = prefs[Keys.DEFAULT_MIN_SCORE] ?: 0
        )
    }

    suspend fun setApiCredentials(userId: String, apiKey: String) {
        context.dataStore.edit {
            it[Keys.USER_ID] = userId.trim()
            it[Keys.API_KEY] = apiKey.trim()
        }
    }

    suspend fun setBlacklist(tags: List<String>) {
        context.dataStore.edit {
            it[Keys.BLACKLIST] = tags.map { t -> t.trim().lowercase() }
                .filter { t -> t.isNotBlank() }
                .distinct()
                .joinToString(" ")
        }
    }

    suspend fun addBlacklistTag(tag: String) {
        val clean = tag.trim().lowercase().removePrefix("-")
        if (clean.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.BLACKLIST] ?: "ai_generated scat gore")
                .split(Regex("[\\s,]+"))
                .filter { it.isNotBlank() }
                .toMutableList()
            if (!current.contains(clean)) {
                current.add(clean)
            }
            prefs[Keys.BLACKLIST] = current.joinToString(" ")
        }
    }

    suspend fun removeBlacklistTag(tag: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.BLACKLIST] ?: "ai_generated scat gore")
                .split(Regex("[\\s,]+"))
                .filter { it.isNotBlank() && !it.equals(tag, ignoreCase = true) }
            prefs[Keys.BLACKLIST] = current.joinToString(" ")
        }
    }

    suspend fun setGridColumns(columns: Int) {
        context.dataStore.edit { it[Keys.GRID_COLUMNS] = columns.coerceIn(2, 4) }
    }

    suspend fun setLayoutMode(mode: LayoutMode) {
        context.dataStore.edit { it[Keys.LAYOUT_MODE] = mode.name }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    suspend fun setAutoPlayVideos(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PLAY_VIDEOS] = enabled }
    }

    suspend fun setMuteVideosByDefault(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MUTE_VIDEOS] = enabled }
    }

    suspend fun setRecordHistory(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RECORD_HISTORY] = enabled }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setPrivacyScreen(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PRIVACY_SCREEN] = enabled }
    }

    suspend fun setHideFromGallery(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_FROM_GALLERY] = enabled }
    }

    suspend fun setDiscreetIcon(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DISCREET_ICON] = enabled }
    }

    suspend fun setAccentTheme(theme: AccentTheme) {
        context.dataStore.edit { it[Keys.ACCENT_THEME] = theme.name }
    }

    suspend fun setPureAmoledBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PURE_AMOLED] = enabled }
    }

    suspend fun setDefaultMinScore(score: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_MIN_SCORE] = score.coerceAtLeast(0) }
    }

    companion object {
        /**
         * Parses a pasted Rule34 API credential string such as:
         * "&api_key=abcdef123456&user_id=987654" or full URL or two lines.
         */
        fun parseCredentialsString(raw: String): Pair<String, String>? {
            val apiKeyMatch = Regex("api_key=([A-Za-z0-9_\\-]+)").find(raw)
            val userIdMatch = Regex("user_id=([0-9]+)").find(raw)
            if (apiKeyMatch != null && userIdMatch != null) {
                return userIdMatch.groupValues[1] to apiKeyMatch.groupValues[1]
            }
            return null
        }
    }
}
