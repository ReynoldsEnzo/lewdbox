package com.r34browser.app.data.prefs

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.r34browser.app.BuildConfig
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.DoujinLanguage
import com.r34browser.app.data.model.DoujinSort
import com.r34browser.app.data.model.DoujinSource
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.ReadingMode
import com.r34browser.app.data.model.SearchPreset
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.security.PinHasher
import com.r34browser.app.data.security.PinLockoutPolicy
import com.r34browser.app.data.security.SecretCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "r34_settings")

private val DEFAULT_USER_ID: String = BuildConfig.DEFAULT_R34_USER_ID
private val DEFAULT_API_KEY: String = BuildConfig.DEFAULT_R34_API_KEY

data class AppSettings(
    val userId: String = DEFAULT_USER_ID,
    val apiKey: String = DEFAULT_API_KEY,
    val gelbooruUserId: String = "",
    val gelbooruApiKey: String = "",
    val activeBooru: BooruSource = BooruSource.RULE34,
    val activeSubreddit: String = "hentai",
    val savedSubreddits: List<String> = DEFAULT_SAVED_SUBREDDITS,
    val activeDoujinSource: DoujinSource = DoujinSource.HITOMI,
    val doujinLanguage: DoujinLanguage = DoujinLanguage.ALL,
    val doujinSort: DoujinSort = DoujinSort.POPULAR,
    val readingMode: ReadingMode = ReadingMode.WEBTOON,
    val blacklist: List<String> = DEFAULT_BLACKLIST,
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
    val showWebMode: Boolean = false,
    val volumeButtonNav: Boolean = true,
    val panicShakeEnabled: Boolean = false,
    val customPin: String = "",
    val decoyPin: String = "",
    val failedPinAttempts: Int = 0,
    val pinLockoutUntilMs: Long = 0L,
    val pinLockoutElapsedMs: Long = 0L,
    val accentTheme: AccentTheme = AccentTheme.MINT,
    val pureAmoledBlack: Boolean = false,
    val defaultMinScore: Int = 0,
    val gridVideoPreview: Boolean = false,
    val gridVideoPreviewWifiOnly: Boolean = true,
    val useDohDns: Boolean = true,
    val searchPresets: List<SearchPreset> = DEFAULT_SEARCH_PRESETS
) {
    val hasApiCredentials: Boolean
        get() = userId.isNotBlank() && apiKey.isNotBlank()

    val hasAnyLock: Boolean
        get() = biometricLock || customPin.isNotBlank()

    companion object {
        val DEFAULT_BLACKLIST = listOf("ai_generated", "scat", "gore")
        val DEFAULT_SAVED_SUBREDDITS = listOf(
            "hentai",
            "rule34",
            "HENTAI_GIF",
            "hentaigifs",
            "nsfw",
            "nsfw_gif",
            "gonewild",
            "ecchi"
        )
        val DECOY_UNSUPPORTED_SOURCES = setOf(
            BooruSource.REDGIFS,
            BooruSource.REDDIT,
            BooruSource.KEMONO,
            BooruSource.COOMER
        )
        val DEFAULT_SEARCH_PRESETS = listOf(
            SearchPreset("p_3d_sound", "3D + Sound", "3d sound", MediaFilter.VIDEOS.name, SortMode.TOP_SCORE.name),
            SearchPreset("p_top_vid", "Top Videos", "video", MediaFilter.VIDEOS.name, SortMode.TOP_SCORE.name),
            SearchPreset("p_comics", "HD Comics", "comic english", MediaFilter.IMAGES.name, SortMode.TOP_SCORE.name),
            SearchPreset("p_animated", "GIF Loops", "animated", MediaFilter.ANIMATED.name, SortMode.TOP_SCORE.name)
        )

        /**
         * Builds a sanitized, ephemeral [AppSettings] snapshot for Decoy Safe Mode.
         * Inherits only benign display/playback preferences and strips all secrets, PINs,
         * blacklists, custom presets, saved subreddits, and Web Mode access.
         */
        fun decoyFrom(persisted: AppSettings): AppSettings {
            val safeBooru = when {
                persisted.activeBooru in DECOY_UNSUPPORTED_SOURCES ->
                    if (persisted.hasApiCredentials) BooruSource.RULE34 else BooruSource.DANBOORU
                persisted.activeBooru == BooruSource.RULE34 && !persisted.hasApiCredentials ->
                    BooruSource.DANBOORU
                persisted.activeBooru == BooruSource.GELBOORU &&
                    (persisted.gelbooruUserId.isBlank() || persisted.gelbooruApiKey.isBlank()) ->
                    BooruSource.DANBOORU
                else -> persisted.activeBooru
            }
            return AppSettings(
                userId = "",
                apiKey = "",
                gelbooruUserId = "",
                gelbooruApiKey = "",
                activeBooru = safeBooru,
                activeSubreddit = "hentai",
                savedSubreddits = DEFAULT_SAVED_SUBREDDITS,
                activeDoujinSource = DoujinSource.HITOMI,
                doujinLanguage = DoujinLanguage.ALL,
                doujinSort = DoujinSort.POPULAR,
                readingMode = persisted.readingMode,
                blacklist = DEFAULT_BLACKLIST,
                gridColumns = persisted.gridColumns,
                layoutMode = persisted.layoutMode,
                dataSaver = persisted.dataSaver,
                autoPlayVideos = persisted.autoPlayVideos,
                muteVideosByDefault = persisted.muteVideosByDefault,
                recordHistory = false,
                biometricLock = false,
                privacyScreen = persisted.privacyScreen,
                hideFromGallery = false,
                discreetIcon = false,
                showWebMode = false,
                volumeButtonNav = persisted.volumeButtonNav,
                panicShakeEnabled = persisted.panicShakeEnabled,
                customPin = "",
                decoyPin = "",
                failedPinAttempts = 0,
                pinLockoutUntilMs = 0L,
                pinLockoutElapsedMs = 0L,
                accentTheme = persisted.accentTheme,
                pureAmoledBlack = persisted.pureAmoledBlack,
                defaultMinScore = 0,
                gridVideoPreview = persisted.gridVideoPreview,
                gridVideoPreviewWifiOnly = persisted.gridVideoPreviewWifiOnly,
                useDohDns = persisted.useDohDns,
                searchPresets = DEFAULT_SEARCH_PRESETS
            )
        }
    }
}

class SettingsRepository(
    private val context: Context,
    private val dataStoreOverride: DataStore<Preferences>? = null
) {
    private val store: DataStore<Preferences>
        get() = dataStoreOverride ?: context.dataStore
    private object Keys {
        val USER_ID = stringPreferencesKey("user_id")
        val API_KEY = stringPreferencesKey("api_key")
        val GELBOORU_USER_ID = stringPreferencesKey("gelbooru_user_id")
        val GELBOORU_API_KEY = stringPreferencesKey("gelbooru_api_key")
        val ACTIVE_BOORU = stringPreferencesKey("active_booru")
        val ACTIVE_SUBREDDIT = stringPreferencesKey("active_subreddit")
        val SAVED_SUBREDDITS = stringPreferencesKey("saved_subreddits")
        val ACTIVE_DOUJIN_SOURCE = stringPreferencesKey("active_doujin_source")
        val DOUJIN_LANGUAGE = stringPreferencesKey("doujin_language")
        val DOUJIN_SORT = stringPreferencesKey("doujin_sort")
        val READING_MODE = stringPreferencesKey("reading_mode")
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
        val SHOW_WEB_MODE = booleanPreferencesKey("show_web_mode")
        val VOLUME_BUTTON_NAV = booleanPreferencesKey("volume_button_nav")
        val PANIC_SHAKE = booleanPreferencesKey("panic_shake")
        val CUSTOM_PIN = stringPreferencesKey("custom_pin")
        val DECOY_PIN = stringPreferencesKey("decoy_pin")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val PIN_LOCKOUT_UNTIL_MS = longPreferencesKey("pin_lockout_until_ms")
        val PIN_LOCKOUT_ELAPSED_MS = longPreferencesKey("pin_lockout_elapsed_ms")
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val PURE_AMOLED = booleanPreferencesKey("pure_amoled")
        val DEFAULT_MIN_SCORE = intPreferencesKey("default_min_score")
        val GRID_VIDEO_PREVIEW = booleanPreferencesKey("grid_video_preview")
        val GRID_VIDEO_PREVIEW_WIFI_ONLY = booleanPreferencesKey("grid_video_preview_wifi_only")
        val USE_DOH_DNS = booleanPreferencesKey("use_doh_dns")
        val SEARCH_PRESETS = stringPreferencesKey("search_presets")
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Cache decrypted API keys keyed by raw stored ciphertext so unrelated DataStore edits
    // never trigger repeated Android Keystore Binder IPC inside settingsFlow.map.
    private val decryptedSecretCache = ConcurrentHashMap<String, String>()

    private fun decryptSecretCached(stored: String): String {
        val clean = stored.trim()
        if (clean.isEmpty()) return ""
        if (!SecretCipher.isEncrypted(clean)) return clean
        decryptedSecretCache[clean]?.let { return it }
        val decrypted = SecretCipher.decrypt(clean)
        if (decrypted.isNotEmpty()) {
            if (decryptedSecretCache.size >= 8) {
                decryptedSecretCache.clear()
            }
            decryptedSecretCache[clean] = decrypted
        }
        return decrypted
    }

    val settingsFlow: Flow<AppSettings> = store.data.map { prefs ->
        val rawBlacklist = prefs[Keys.BLACKLIST]
        val blacklist = if (rawBlacklist == null) {
            AppSettings.DEFAULT_BLACKLIST
        } else {
            rawBlacklist.split(SPLIT_REGEX).map { it.trim() }.filter { it.isNotBlank() }
        }
        val layoutMode = runCatching { LayoutMode.valueOf(prefs[Keys.LAYOUT_MODE] ?: LayoutMode.GRID.name) }
            .getOrDefault(LayoutMode.GRID)
        val accentTheme = runCatching { AccentTheme.valueOf(prefs[Keys.ACCENT_THEME] ?: AccentTheme.MINT.name) }
            .getOrDefault(AccentTheme.MINT)
        val activeBooru = BooruSource.fromName(prefs[Keys.ACTIVE_BOORU])
        val activeSubreddit = prefs[Keys.ACTIVE_SUBREDDIT]?.takeIf { it.isNotBlank() } ?: "hentai"
        val rawSubs = prefs[Keys.SAVED_SUBREDDITS]
        val savedSubreddits = if (rawSubs == null) {
            AppSettings.DEFAULT_SAVED_SUBREDDITS
        } else {
            rawSubs.split(SPLIT_REGEX).map { it.trim().removePrefix("r/") }.filter { it.isNotBlank() }
        }
        val activeDoujinSource = DoujinSource.fromName(prefs[Keys.ACTIVE_DOUJIN_SOURCE])
        val doujinLanguage = runCatching {
            DoujinLanguage.valueOf(prefs[Keys.DOUJIN_LANGUAGE] ?: DoujinLanguage.ALL.name)
        }.getOrDefault(DoujinLanguage.ALL)
        val doujinSort = runCatching {
            DoujinSort.valueOf(prefs[Keys.DOUJIN_SORT] ?: DoujinSort.POPULAR.name)
        }.getOrDefault(DoujinSort.POPULAR)
        val readingMode = runCatching {
            ReadingMode.valueOf(prefs[Keys.READING_MODE] ?: ReadingMode.WEBTOON.name)
        }.getOrDefault(ReadingMode.WEBTOON)
        val rawPresets = prefs[Keys.SEARCH_PRESETS]
        val searchPresets = if (rawPresets == null) {
            AppSettings.DEFAULT_SEARCH_PRESETS
        } else {
            runCatching { json.decodeFromString<List<SearchPreset>>(rawPresets) }
                .getOrDefault(AppSettings.DEFAULT_SEARCH_PRESETS)
        }

        AppSettings(
            userId = prefs[Keys.USER_ID] ?: DEFAULT_USER_ID,
            apiKey = prefs[Keys.API_KEY]?.let { decryptSecretCached(it) } ?: DEFAULT_API_KEY,
            gelbooruUserId = prefs[Keys.GELBOORU_USER_ID].orEmpty(),
            gelbooruApiKey = prefs[Keys.GELBOORU_API_KEY]?.let { decryptSecretCached(it) }.orEmpty(),
            activeBooru = activeBooru,
            activeSubreddit = activeSubreddit,
            savedSubreddits = savedSubreddits,
            activeDoujinSource = activeDoujinSource,
            doujinLanguage = doujinLanguage,
            doujinSort = doujinSort,
            readingMode = readingMode,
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
            showWebMode = prefs[Keys.SHOW_WEB_MODE] ?: false,
            volumeButtonNav = prefs[Keys.VOLUME_BUTTON_NAV] ?: true,
            panicShakeEnabled = prefs[Keys.PANIC_SHAKE] ?: false,
            customPin = prefs[Keys.CUSTOM_PIN].orEmpty(),
            decoyPin = prefs[Keys.DECOY_PIN].orEmpty(),
            failedPinAttempts = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0,
            pinLockoutUntilMs = prefs[Keys.PIN_LOCKOUT_UNTIL_MS] ?: 0L,
            pinLockoutElapsedMs = prefs[Keys.PIN_LOCKOUT_ELAPSED_MS] ?: 0L,
            accentTheme = accentTheme,
            pureAmoledBlack = prefs[Keys.PURE_AMOLED] ?: false,
            defaultMinScore = prefs[Keys.DEFAULT_MIN_SCORE] ?: 0,
            gridVideoPreview = prefs[Keys.GRID_VIDEO_PREVIEW] ?: false,
            gridVideoPreviewWifiOnly = prefs[Keys.GRID_VIDEO_PREVIEW_WIFI_ONLY] ?: true,
            useDohDns = prefs[Keys.USE_DOH_DNS] ?: true,
            searchPresets = searchPresets
        )
    }

    suspend fun setApiCredentials(userId: String, apiKey: String) {
        val cleanKey = apiKey.trim()
        val encryptedKey = withContext(Dispatchers.Default) { SecretCipher.encrypt(cleanKey) }
        if (encryptedKey.isNotEmpty()) {
            decryptedSecretCache[encryptedKey] = cleanKey
        }
        store.edit {
            it[Keys.USER_ID] = userId.trim()
            it[Keys.API_KEY] = encryptedKey
        }
    }

    suspend fun setGelbooruCredentials(userId: String, apiKey: String) {
        val cleanKey = apiKey.trim()
        val encryptedKey = withContext(Dispatchers.Default) { SecretCipher.encrypt(cleanKey) }
        if (encryptedKey.isNotEmpty()) {
            decryptedSecretCache[encryptedKey] = cleanKey
        }
        store.edit {
            it[Keys.GELBOORU_USER_ID] = userId.trim()
            it[Keys.GELBOORU_API_KEY] = encryptedKey
        }
    }

    suspend fun setActiveBooru(source: BooruSource) {
        store.edit { it[Keys.ACTIVE_BOORU] = source.name }
    }

    suspend fun setActiveSubreddit(subreddit: String) {
        val clean = subreddit.trim().removePrefix("r/").removePrefix("/r/").trim('/')
        if (clean.isBlank()) return
        store.edit { it[Keys.ACTIVE_SUBREDDIT] = clean }
    }

    suspend fun addSavedSubreddit(subreddit: String) {
        val clean = subreddit.trim().removePrefix("r/").removePrefix("/r/").trim('/')
        if (clean.isBlank()) return
        store.edit { prefs ->
            val current = (prefs[Keys.SAVED_SUBREDDITS]
                ?: AppSettings.DEFAULT_SAVED_SUBREDDITS.joinToString(" "))
                .split(SPLIT_REGEX)
                .filter { it.isNotBlank() }
                .toMutableList()
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                current.add(0, clean)
            }
            prefs[Keys.SAVED_SUBREDDITS] = current.joinToString(" ")
            prefs[Keys.ACTIVE_SUBREDDIT] = clean
        }
    }

    suspend fun removeSavedSubreddit(subreddit: String) {
        store.edit { prefs ->
            val current = (prefs[Keys.SAVED_SUBREDDITS]
                ?: AppSettings.DEFAULT_SAVED_SUBREDDITS.joinToString(" "))
                .split(SPLIT_REGEX)
                .filter { it.isNotBlank() && !it.equals(subreddit, ignoreCase = true) }
            prefs[Keys.SAVED_SUBREDDITS] = current.joinToString(" ")
        }
    }

    suspend fun setActiveDoujinSource(source: DoujinSource) {
        store.edit { it[Keys.ACTIVE_DOUJIN_SOURCE] = source.name }
    }

    suspend fun setDoujinLanguage(language: DoujinLanguage) {
        store.edit { it[Keys.DOUJIN_LANGUAGE] = language.name }
    }

    suspend fun setDoujinSort(sort: DoujinSort) {
        store.edit { it[Keys.DOUJIN_SORT] = sort.name }
    }

    suspend fun setReadingMode(mode: ReadingMode) {
        store.edit { it[Keys.READING_MODE] = mode.name }
    }

    suspend fun setBlacklist(tags: List<String>) {
        store.edit {
            it[Keys.BLACKLIST] = tags.map { t -> t.trim().lowercase() }
                .filter { t -> t.isNotBlank() }
                .distinct()
                .joinToString(" ")
        }
    }

    suspend fun addBlacklistTag(tag: String) {
        val clean = tag.trim().lowercase().removePrefix("-")
        if (clean.isBlank()) return
        store.edit { prefs ->
            val current = (prefs[Keys.BLACKLIST] ?: AppSettings.DEFAULT_BLACKLIST.joinToString(" "))
                .split(SPLIT_REGEX)
                .filter { it.isNotBlank() }
                .toMutableList()
            if (!current.contains(clean)) {
                current.add(clean)
            }
            prefs[Keys.BLACKLIST] = current.joinToString(" ")
        }
    }

    suspend fun removeBlacklistTag(tag: String) {
        store.edit { prefs ->
            val current = (prefs[Keys.BLACKLIST] ?: AppSettings.DEFAULT_BLACKLIST.joinToString(" "))
                .split(SPLIT_REGEX)
                .filter { it.isNotBlank() && !it.equals(tag, ignoreCase = true) }
            prefs[Keys.BLACKLIST] = current.joinToString(" ")
        }
    }

    suspend fun setGridColumns(columns: Int) {
        store.edit { it[Keys.GRID_COLUMNS] = columns.coerceIn(2, 4) }
    }

    suspend fun setLayoutMode(mode: LayoutMode) {
        store.edit { it[Keys.LAYOUT_MODE] = mode.name }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        store.edit { it[Keys.DATA_SAVER] = enabled }
    }

    suspend fun setAutoPlayVideos(enabled: Boolean) {
        store.edit { it[Keys.AUTO_PLAY_VIDEOS] = enabled }
    }

    suspend fun setMuteVideosByDefault(enabled: Boolean) {
        store.edit { it[Keys.MUTE_VIDEOS] = enabled }
    }

    suspend fun setRecordHistory(enabled: Boolean) {
        store.edit { it[Keys.RECORD_HISTORY] = enabled }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        store.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setPrivacyScreen(enabled: Boolean) {
        store.edit { it[Keys.PRIVACY_SCREEN] = enabled }
    }

    suspend fun setHideFromGallery(enabled: Boolean) {
        store.edit { it[Keys.HIDE_FROM_GALLERY] = enabled }
    }

    suspend fun setDiscreetIcon(enabled: Boolean) {
        store.edit { it[Keys.DISCREET_ICON] = enabled }
    }

    suspend fun setShowWebMode(enabled: Boolean) {
        store.edit { it[Keys.SHOW_WEB_MODE] = enabled }
    }

    suspend fun setVolumeButtonNav(enabled: Boolean) {
        store.edit { it[Keys.VOLUME_BUTTON_NAV] = enabled }
    }

    suspend fun setPanicShakeEnabled(enabled: Boolean) {
        store.edit { it[Keys.PANIC_SHAKE] = enabled }
    }

    suspend fun setVaultPins(
        realPin: String,
        decoyPin: String,
        keepExistingDecoyIfBlank: Boolean = false
    ) {
        val cleanReal = realPin.trim()
        val cleanDecoy = decoyPin.trim()
        require(cleanReal.isEmpty() || cleanDecoy.isEmpty() || cleanReal != cleanDecoy) {
            "Primary PIN and Decoy PIN must be different."
        }
        // Run PBKDF2 off the main/IO DataStore lock before editing preferences
        if (cleanReal.isNotEmpty() && cleanDecoy.isEmpty() && keepExistingDecoyIfBlank) {
            val existingDecoy = store.data.first()[Keys.DECOY_PIN].orEmpty()
            if (existingDecoy.isNotBlank()) {
                val collidesWithDecoy = withContext(Dispatchers.Default) {
                    PinHasher.verifyPin(cleanReal, existingDecoy)
                }
                if (collidesWithDecoy) {
                    throw IllegalArgumentException("New Primary PIN cannot match your existing Decoy PIN.")
                }
            }
        }
        val hashedReal = withContext(Dispatchers.Default) {
            if (cleanReal.isEmpty()) "" else PinHasher.hashPin(cleanReal)
        }
        val hashedDecoy = withContext(Dispatchers.Default) {
            if (cleanDecoy.isEmpty()) "" else PinHasher.hashPin(cleanDecoy)
        }
        store.edit { prefs ->
            prefs[Keys.CUSTOM_PIN] = hashedReal
            if (cleanReal.isEmpty()) {
                prefs[Keys.DECOY_PIN] = ""
            } else if (cleanDecoy.isNotEmpty() || !keepExistingDecoyIfBlank) {
                prefs[Keys.DECOY_PIN] = hashedDecoy
            }
        }
    }

    suspend fun setAccentTheme(theme: AccentTheme) {
        store.edit { it[Keys.ACCENT_THEME] = theme.name }
    }

    suspend fun setPureAmoledBlack(enabled: Boolean) {
        store.edit { it[Keys.PURE_AMOLED] = enabled }
    }

    suspend fun setDefaultMinScore(score: Int) {
        store.edit { it[Keys.DEFAULT_MIN_SCORE] = score.coerceAtLeast(0) }
    }

    suspend fun setGridVideoPreview(enabled: Boolean) {
        store.edit { it[Keys.GRID_VIDEO_PREVIEW] = enabled }
    }

    suspend fun setGridVideoPreviewWifiOnly(enabled: Boolean) {
        store.edit { it[Keys.GRID_VIDEO_PREVIEW_WIFI_ONLY] = enabled }
    }

    suspend fun setUseDohDns(enabled: Boolean) {
        store.edit { it[Keys.USE_DOH_DNS] = enabled }
    }

    suspend fun addSearchPreset(preset: SearchPreset) {
        store.edit { prefs ->
            val current = prefs[Keys.SEARCH_PRESETS]?.let { raw ->
                runCatching { json.decodeFromString<List<SearchPreset>>(raw) }.getOrNull()
            } ?: AppSettings.DEFAULT_SEARCH_PRESETS
            val updated = listOf(preset) + current.filterNot { it.id == preset.id || it.label.equals(preset.label, ignoreCase = true) }
            prefs[Keys.SEARCH_PRESETS] = json.encodeToString(updated.take(16))
        }
    }

    suspend fun removeSearchPreset(id: String) {
        store.edit { prefs ->
            val current = prefs[Keys.SEARCH_PRESETS]?.let { raw ->
                runCatching { json.decodeFromString<List<SearchPreset>>(raw) }.getOrNull()
            } ?: AppSettings.DEFAULT_SEARCH_PRESETS
            val updated = current.filterNot { it.id == id }
            prefs[Keys.SEARCH_PRESETS] = json.encodeToString(updated)
        }
    }

    suspend fun recordPinFailure(
        maxAttempts: Int = PinLockoutPolicy.MAX_ATTEMPTS,
        lockoutDurationMs: Long = PinLockoutPolicy.LOCKOUT_DURATION_MS
    ) {
        store.edit { prefs ->
            val nextAttempts = (prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0) + 1
            if (nextAttempts >= maxAttempts) {
                prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
                prefs[Keys.PIN_LOCKOUT_UNTIL_MS] = System.currentTimeMillis() + lockoutDurationMs
                prefs[Keys.PIN_LOCKOUT_ELAPSED_MS] = SystemClock.elapsedRealtime() + lockoutDurationMs
            } else {
                prefs[Keys.FAILED_PIN_ATTEMPTS] = nextAttempts
            }
        }
    }

    suspend fun clearPinFailures() {
        store.edit { prefs ->
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.PIN_LOCKOUT_UNTIL_MS] = 0L
            prefs[Keys.PIN_LOCKOUT_ELAPSED_MS] = 0L
        }
    }

    suspend fun upgradeLegacyPin(isDecoy: Boolean, plaintextPin: String) {
        val hashed = withContext(Dispatchers.Default) { PinHasher.hashPin(plaintextPin) }
        if (hashed.isBlank()) return
        store.edit { prefs ->
            if (isDecoy) {
                prefs[Keys.DECOY_PIN] = hashed
            } else {
                prefs[Keys.CUSTOM_PIN] = hashed
            }
        }
    }

    /**
     * Atomically applies restored backup preferences in a single DataStore disk write.
     */
    suspend fun applyBackupSettings(
        blacklist: List<String>,
        savedSubreddits: List<String>,
        searchPresets: List<SearchPreset>
    ) {
        store.edit { prefs ->
            if (blacklist.isNotEmpty()) {
                val existing = (prefs[Keys.BLACKLIST] ?: AppSettings.DEFAULT_BLACKLIST.joinToString(" "))
                    .split(SPLIT_REGEX).map { it.trim().lowercase() }.filter { it.isNotBlank() }
                val cleanIncoming = blacklist.map { it.trim().lowercase().removePrefix("-") }.filter { it.isNotBlank() }
                prefs[Keys.BLACKLIST] = (existing + cleanIncoming).distinct().joinToString(" ")
            }
            if (savedSubreddits.isNotEmpty()) {
                val existingSubs = (prefs[Keys.SAVED_SUBREDDITS]
                    ?: AppSettings.DEFAULT_SAVED_SUBREDDITS.joinToString(" "))
                    .split(SPLIT_REGEX).map { it.trim().removePrefix("r/") }.filter { it.isNotBlank() }
                val cleanIncoming = savedSubreddits.map { it.trim().removePrefix("r/").removePrefix("/r/").trim('/') }
                    .filter { it.isNotBlank() }
                prefs[Keys.SAVED_SUBREDDITS] = (existingSubs + cleanIncoming).distinctBy { it.lowercase() }.joinToString(" ")
            }
            if (searchPresets.isNotEmpty()) {
                val existingPresets = prefs[Keys.SEARCH_PRESETS]?.let { raw ->
                    runCatching { json.decodeFromString<List<SearchPreset>>(raw) }.getOrNull()
                } ?: AppSettings.DEFAULT_SEARCH_PRESETS
                val merged = (searchPresets + existingPresets)
                    .distinctBy { it.label.lowercase() }
                    .take(16)
                prefs[Keys.SEARCH_PRESETS] = json.encodeToString(merged)
            }
        }
    }

    companion object {
        private val SPLIT_REGEX = Regex("[\\s,]+")
        private val API_KEY_REGEX = Regex("api_key=([A-Za-z0-9_\\-]+)")
        private val USER_ID_REGEX = Regex("user_id=([0-9]+)")

        fun parseCredentialsString(raw: String): Pair<String, String>? {
            val apiKeyMatch = API_KEY_REGEX.find(raw)
            val userIdMatch = USER_ID_REGEX.find(raw)
            if (apiKeyMatch != null && userIdMatch != null) {
                return userIdMatch.groupValues[1] to apiKeyMatch.groupValues[1]
            }
            return null
        }
    }
}
