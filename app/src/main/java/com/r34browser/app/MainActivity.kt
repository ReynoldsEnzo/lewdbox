package com.r34browser.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material3.CircularProgressIndicator
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.security.PinHasher
import com.r34browser.app.ui.MainViewModel
import com.r34browser.app.ui.screens.DoujinReaderScreen
import com.r34browser.app.ui.screens.DoujinScreen
import com.r34browser.app.ui.screens.DownloadsScreen
import com.r34browser.app.ui.screens.ExploreScreen
import com.r34browser.app.ui.screens.LibraryScreen
import com.r34browser.app.ui.screens.ReelsScreen
import com.r34browser.app.ui.screens.SearchScreen
import com.r34browser.app.ui.screens.SettingsScreen
import com.r34browser.app.ui.screens.ViewerScreen
import com.r34browser.app.ui.screens.WebModeScreen
import com.r34browser.app.ui.theme.R34BrowserTheme
import kotlin.math.sqrt

private object Routes {
    const val EXPLORE = "explore"
    const val DOUJINS = "doujins"
    const val LIBRARY = "library"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val VIEWER = "viewer"
    const val REELS = "reels"
    const val DOUJIN_READER = "doujin_reader"
    const val WEB = "web"
    const val API_HELPER = "api_helper"
    const val CLOUDFLARE_WEB = "cloudflare_web"
}

class MainActivity : AppCompatActivity(), SensorEventListener {

    private val viewModel: MainViewModel by viewModels()
    private var isUnlocked by mutableStateOf(false)
    private var hasPromptedBiometric = false
    private var activeRouteName: String = Routes.EXPLORE

    private var sensorManager: SensorManager? = null
    private var isSensorRegistered = false
    private var lastShakeTimestampMs: Long = 0L
    private var shakeCount: Int = 0
    private var backgroundedAtMs: Long = 0L

    private fun updateAccelerometerRegistration(shouldListen: Boolean) {
        if (shouldListen && !isSensorRegistered) {
            val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (accel != null) {
                sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
                isSensorRegistered = true
            }
        } else if (!shouldListen && isSensorRegistered) {
            sensorManager?.unregisterListener(this)
            isSensorRegistered = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager

        setContent {
            val loadedSettings by viewModel.settingsState.collectAsStateWithLifecycle()
            val themeSettings = loadedSettings ?: com.r34browser.app.data.prefs.AppSettings()
            R34BrowserTheme(
                accentTheme = themeSettings.accentTheme,
                pureAmoledBlack = themeSettings.pureAmoledBlack
            ) {
                if (loadedSettings == null) {
                    // Single-source-of-truth cold-start splash: impossible to race with DataStore emission
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    return@R34BrowserTheme
                }

                val settings = loadedSettings!!
                LaunchedEffect(settings.privacyScreen) {
                    if (settings.privacyScreen) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                LaunchedEffect(settings.panicShakeEnabled) {
                    updateAccelerometerRegistration(settings.panicShakeEnabled)
                }

                LaunchedEffect(settings.hasAnyLock, settings.biometricLock) {
                    if (!settings.hasAnyLock) {
                        isUnlocked = true
                        viewModel.onVaultUnlocked(isDecoy = false)
                    } else if (!isUnlocked && settings.biometricLock && settings.customPin.isBlank() && !hasPromptedBiometric) {
                        hasPromptedBiometric = true
                        triggerBiometricAuth()
                    }
                }

                if (settings.hasAnyLock && !isUnlocked) {
                    VaultLockGate(
                        hasPin = settings.customPin.isNotBlank(),
                        hasBiometric = settings.biometricLock,
                        pinLockoutUntilMs = settings.pinLockoutUntilMs,
                        pinLockoutElapsedMs = settings.pinLockoutElapsedMs,
                        onSubmitPin = { entered ->
                            // Run 100k-iteration PBKDF2 verification off the main UI thread
                            val matchResult = withContext(Dispatchers.Default) {
                                when {
                                    PinHasher.verifyPin(entered, settings.customPin) -> "REAL"
                                    settings.decoyPin.isNotBlank() && PinHasher.verifyPin(entered, settings.decoyPin) -> "DECOY"
                                    else -> null
                                }
                            }
                            when (matchResult) {
                                "REAL" -> {
                                    viewModel.clearPinFailures()
                                    if (PinHasher.isLegacyPlaintext(settings.customPin)) {
                                        viewModel.upgradeLegacyPin(isDecoy = false, plaintextPin = entered)
                                    }
                                    isUnlocked = true
                                    viewModel.onVaultUnlocked(isDecoy = false)
                                    true
                                }
                                "DECOY" -> {
                                    viewModel.clearPinFailures()
                                    if (PinHasher.isLegacyPlaintext(settings.decoyPin)) {
                                        viewModel.upgradeLegacyPin(isDecoy = true, plaintextPin = entered)
                                    }
                                    isUnlocked = true
                                    viewModel.onVaultUnlocked(isDecoy = true)
                                    true
                                }
                                else -> {
                                    viewModel.recordPinFailure()
                                    false
                                }
                            }
                        },
                        onBiometricClick = { triggerBiometricAuth() }
                    )
                } else {
                    R34BrowserRoot(
                        viewModel = viewModel,
                        onRouteChanged = { activeRouteName = it }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val s = viewModel.settings.value
        updateAccelerometerRegistration(s.panicShakeEnabled)
        // Re-lock vault when returning after >15s in background
        if (s.hasAnyLock && backgroundedAtMs > 0L && (System.currentTimeMillis() - backgroundedAtMs) > 15_000L) {
            isUnlocked = false
            hasPromptedBiometric = false
        }
        backgroundedAtMs = 0L
    }

    override fun onPause() {
        super.onPause()
        updateAccelerometerRegistration(false)
    }

    override fun onStop() {
        super.onStop()
        if (viewModel.settings.value.hasAnyLock && isUnlocked) {
            backgroundedAtMs = System.currentTimeMillis()
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !viewModel.settings.value.panicShakeEnabled) return
        val gx = event.values[0] / SensorManager.GRAVITY_EARTH
        val gy = event.values[1] / SensorManager.GRAVITY_EARTH
        val gz = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt((gx * gx + gy * gy + gz * gz).toDouble())
        if (gForce > 2.75) {
            val now = System.currentTimeMillis()
            if (now - lastShakeTimestampMs < 650L) {
                shakeCount++
            } else {
                shakeCount = 1
            }
            lastShakeTimestampMs = now
            if (shakeCount >= 2) {
                shakeCount = 0
                if (viewModel.settings.value.hasAnyLock) {
                    isUnlocked = false
                }
                moveTaskToBack(true)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val navEnabled = viewModel.settings.value.volumeButtonNav
        val onMediaScreen = activeRouteName in setOf(Routes.VIEWER, Routes.REELS, Routes.DOUJIN_READER)
        if (navEnabled && onMediaScreen) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                viewModel.emitVolumeKey(+1)
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                viewModel.emitVolumeKey(-1)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun triggerBiometricAuth() {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            // Fail-closed if a PIN is configured; only bypass when biometric is the sole lock and hardware is unavailable
            if (viewModel.settings.value.customPin.isBlank()) {
                isUnlocked = true
                viewModel.onVaultUnlocked(isDecoy = false)
            }
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isUnlocked = true
                    viewModel.onVaultUnlocked(isDecoy = false)
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock")
            .setSubtitle("Use your fingerprint or device credentials")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun VaultLockGate(
    hasPin: Boolean,
    hasBiometric: Boolean,
    pinLockoutUntilMs: Long,
    pinLockoutElapsedMs: Long,
    onSubmitPin: suspend (String) -> Boolean,
    onBiometricClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pinInput by remember { mutableStateOf("") }
    var wrongPin by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }

    fun remainingLockoutSeconds(): Int {
        val wallRemMs = (pinLockoutUntilMs - System.currentTimeMillis()).coerceIn(0L, 60_000L)
        val elapsedNow = SystemClock.elapsedRealtime()
        val elapsedRemMs = if (pinLockoutElapsedMs > 0L && pinLockoutElapsedMs > elapsedNow && (pinLockoutElapsedMs - elapsedNow) <= 60_000L) {
            pinLockoutElapsedMs - elapsedNow
        } else {
            0L
        }
        return ((maxOf(wallRemMs, elapsedRemMs) + 999L) / 1000L).toInt().coerceAtLeast(0)
    }

    var lockoutSecondsLeft by remember(pinLockoutUntilMs, pinLockoutElapsedMs) {
        mutableIntStateOf(remainingLockoutSeconds())
    }

    LaunchedEffect(pinLockoutUntilMs, pinLockoutElapsedMs) {
        while (true) {
            val rem = remainingLockoutSeconds()
            lockoutSecondsLeft = rem
            if (rem <= 0) break
            kotlinx.coroutines.delay(500L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp)
        ) {
            Icon(
                imageVector = if (hasPin) Icons.Default.Lock else Icons.Default.Fingerprint,
                contentDescription = "Locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(62.dp)
            )
            Text("App Locked", style = MaterialTheme.typography.titleLarge)

            if (hasPin) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        if (it.length <= 8 && it.all(Char::isDigit)) {
                            pinInput = it
                            wrongPin = false
                        }
                    },
                    enabled = lockoutSecondsLeft == 0 && !isVerifying,
                    label = { Text("PIN Code") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = wrongPin,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(0.75f)
                )
                if (lockoutSecondsLeft > 0) {
                    Text(
                        "Too many failed attempts. Wait ${lockoutSecondsLeft}s.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                } else if (wrongPin) {
                    Text("Incorrect PIN", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        if (lockoutSecondsLeft > 0 || isVerifying || pinInput.isBlank()) return@Button
                        val candidate = pinInput
                        isVerifying = true
                        scope.launch {
                            val ok = onSubmitPin(candidate)
                            isVerifying = false
                            if (!ok) {
                                wrongPin = true
                                pinInput = ""
                            }
                        }
                    },
                    enabled = lockoutSecondsLeft == 0 && !isVerifying && pinInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(0.75f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Unlock")
                    }
                }
            }

            if (hasBiometric) {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onBiometricClick,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Biometric Unlock")
                }
            }
        }
    }
}

@Composable
private fun R34BrowserRoot(
    viewModel: MainViewModel,
    onRouteChanged: (String) -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val exploreState by viewModel.exploreState.collectAsStateWithLifecycle()
    val reelsState by viewModel.reelsState.collectAsStateWithLifecycle()
    val doujinState by viewModel.doujinState.collectAsStateWithLifecycle()
    val doujinReaderState by viewModel.doujinReaderState.collectAsStateWithLifecycle()
    val cloudflareWebUrl by viewModel.cloudflareWebUrl.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isDecoySafeMode by viewModel.isDecoySafeMode.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val savedSearches by viewModel.savedSearches.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val viewHistory by viewModel.viewHistory.collectAsStateWithLifecycle()
    val followedCreators by viewModel.followedCreators.collectAsStateWithLifecycle()
    val suggestions by viewModel.autocomplete.collectAsStateWithLifecycle()
    val isLoadingSuggestions by viewModel.isLoadingAutocomplete.collectAsStateWithLifecycle()
    val viewerContext by viewModel.viewerContext.collectAsStateWithLifecycle()
    val commentsMap by viewModel.commentsMap.collectAsStateWithLifecycle()
    val notesMap by viewModel.notesMap.collectAsStateWithLifecycle()
    val tagCategoryCache by viewModel.tagCategoryCache.collectAsStateWithLifecycle()
    val loadingCommentsPostId by viewModel.loadingCommentsPostId.collectAsStateWithLifecycle()
    val downloadingIds by viewModel.downloadingPostIds.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedPostIds.collectAsStateWithLifecycle()
    val downloadedMedia by viewModel.downloadedMedia.collectAsStateWithLifecycle()
    val downloadedDoujins by viewModel.downloadedDoujins.collectAsStateWithLifecycle()
    val downloadedDoujinKeys by viewModel.downloadedDoujinKeys.collectAsStateWithLifecycle()
    val doujinFavorites by viewModel.doujinFavorites.collectAsStateWithLifecycle()
    val doujinFavoriteKeys by viewModel.doujinFavoriteKeys.collectAsStateWithLifecycle()
    val doujinProgressMap by viewModel.doujinProgressMap.collectAsStateWithLifecycle()
    val activeDownloadTasks by viewModel.activeDownloadTasks.collectAsStateWithLifecycle()
    val isImportingFavorites by viewModel.isImportingFavorites.collectAsStateWithLifecycle()
    val storageBreakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val updateInstallState by viewModel.updateInstallState.collectAsStateWithLifecycle()
    var exploreScrollToTopTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.EXPLORE
    LaunchedEffect(currentRoute) {
        onRouteChanged(currentRoute)
    }

    val showNavChrome = currentRoute in setOf(
        Routes.EXPLORE,
        Routes.DOUJINS,
        Routes.LIBRARY,
        Routes.DOWNLOADS,
        Routes.SETTINGS
    )
    val configuration = LocalConfiguration.current
    val useNavigationRail = configuration.screenWidthDp >= 600

    val navigateToTopTab: (String) -> Unit = { route ->
        when (route) {
            Routes.EXPLORE -> {
                if (currentRoute == Routes.EXPLORE) {
                    exploreScrollToTopTrigger++
                } else {
                    navController.navigate(Routes.EXPLORE) {
                        popUpTo(Routes.EXPLORE) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
            Routes.DOUJINS -> {
                viewModel.ensureDoujinsLoaded()
                navController.navigate(Routes.DOUJINS) {
                    popUpTo(Routes.EXPLORE) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            Routes.DOWNLOADS -> {
                viewModel.syncExistingDownloads()
                navController.navigate(Routes.DOWNLOADS) {
                    popUpTo(Routes.EXPLORE) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            Routes.SETTINGS -> {
                viewModel.refreshCacheSize()
                navController.navigate(Routes.SETTINGS) {
                    popUpTo(Routes.EXPLORE) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            else -> {
                navController.navigate(route) {
                    popUpTo(Routes.EXPLORE) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showNavChrome && !useNavigationRail) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = currentRoute == Routes.EXPLORE,
                        onClick = { navigateToTopTab(Routes.EXPLORE) },
                        icon = { Icon(Icons.Default.Explore, contentDescription = "Explore") },
                        label = { Text("Explore", fontSize = 11.sp) }
                    )
                    if (!isDecoySafeMode) {
                        NavigationBarItem(
                            selected = currentRoute == Routes.DOUJINS,
                            onClick = { navigateToTopTab(Routes.DOUJINS) },
                            icon = { Icon(Icons.Default.AutoStories, contentDescription = "Manga") },
                            label = { Text("Manga", fontSize = 11.sp) }
                        )
                    }
                    NavigationBarItem(
                        selected = currentRoute == Routes.LIBRARY,
                        onClick = { navigateToTopTab(Routes.LIBRARY) },
                        icon = { Icon(Icons.Default.CollectionsBookmark, contentDescription = "Favorites") },
                        label = { Text("Favorites", fontSize = 11.sp) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.DOWNLOADS,
                        onClick = { navigateToTopTab(Routes.DOWNLOADS) },
                        icon = { Icon(Icons.Default.Download, contentDescription = "Downloads") },
                        label = { Text("Downloads", fontSize = 10.sp) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = { navigateToTopTab(Routes.SETTINGS) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings", fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { innerPadding ->
        val isImmersiveRoute = currentRoute in setOf(Routes.VIEWER, Routes.REELS, Routes.DOUJIN_READER)
        val contentModifier = if (isImmersiveRoute) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        }

        Row(modifier = Modifier.fillMaxSize()) {
            if (showNavChrome && useNavigationRail) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    Spacer(Modifier.height(12.dp))
                    NavigationRailItem(
                        selected = currentRoute == Routes.EXPLORE,
                        onClick = { navigateToTopTab(Routes.EXPLORE) },
                        icon = { Icon(Icons.Default.Explore, contentDescription = "Explore") },
                        label = { Text("Explore", fontSize = 11.sp) }
                    )
                    if (!isDecoySafeMode) {
                        NavigationRailItem(
                            selected = currentRoute == Routes.DOUJINS,
                            onClick = { navigateToTopTab(Routes.DOUJINS) },
                            icon = { Icon(Icons.Default.AutoStories, contentDescription = "Manga") },
                            label = { Text("Manga", fontSize = 11.sp) }
                        )
                    }
                    NavigationRailItem(
                        selected = currentRoute == Routes.LIBRARY,
                        onClick = { navigateToTopTab(Routes.LIBRARY) },
                        icon = { Icon(Icons.Default.CollectionsBookmark, contentDescription = "Favorites") },
                        label = { Text("Favorites", fontSize = 11.sp) }
                    )
                    NavigationRailItem(
                        selected = currentRoute == Routes.DOWNLOADS,
                        onClick = { navigateToTopTab(Routes.DOWNLOADS) },
                        icon = { Icon(Icons.Default.Download, contentDescription = "Downloads") },
                        label = { Text("Downloads", fontSize = 10.sp) }
                    )
                    NavigationRailItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = { navigateToTopTab(Routes.SETTINGS) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings", fontSize = 11.sp) }
                    )
                }
            }

            NavHost(
                navController = navController,
                startDestination = Routes.EXPLORE,
                modifier = contentModifier.weight(1f)
            ) {
            composable(Routes.EXPLORE) {
                ExploreScreen(
                    state = exploreState,
                    settings = settings,
                    savedSearches = if (isDecoySafeMode) emptyList() else savedSearches,
                    followedCreators = if (isDecoySafeMode) emptyList() else followedCreators,
                    collections = if (isDecoySafeMode) emptyList() else collections,
                    favoriteIds = if (isDecoySafeMode) emptySet() else favoriteIds,
                    downloadingIds = downloadingIds,
                    downloadedIds = if (isDecoySafeMode) emptySet() else downloadedIds,
                    scrollToTopTrigger = exploreScrollToTopTrigger,
                    onSelectBooru = { viewModel.setActiveBooru(it) },
                    onToggleCrossSearch = { viewModel.toggleCrossSearch() },
                    onSelectSubreddit = { viewModel.selectSubreddit(it) },
                    onAddSubreddit = { viewModel.addSavedSubreddit(it) },
                    onRemoveSubreddit = { viewModel.removeSavedSubreddit(it) },
                    onOpenForYou = { viewModel.loadForYouRecommendations() },
                    onTriggerSurpriseRandom = { viewModel.triggerSurpriseRandom() },
                    onOpenFollowedCreator = { viewModel.openFollowedCreator(it) },
                    onDeleteFollowedCreator = { viewModel.deleteFollowedCreator(it) },
                    onOpenReels = {
                        viewModel.loadReels(reset = true)
                        navController.navigate(Routes.REELS)
                    },
                    onOpenSearch = { navController.navigate(Routes.SEARCH) },
                    onApplyQuickQuery = { query ->
                        viewModel.applySearchTags(query.split(Regex("\\s+")).filter { it.isNotBlank() })
                    },
                    onApplySearchPreset = { viewModel.applySearchPreset(it) },
                    onSaveSearchPreset = { viewModel.saveCurrentAsPreset(it) },
                    onRemoveSearchPreset = { viewModel.removeSearchPreset(it) },
                    onClearSearch = { viewModel.applySearchTags(emptyList()) },
                    onRefresh = { viewModel.loadPosts(reset = true, isPullToRefresh = true) },
                    onLoadMore = { viewModel.loadPosts(reset = false) },
                    onPostClick = { index ->
                        val activeList = exploreState.visiblePosts
                        viewModel.openViewer(
                            posts = activeList,
                            index = index,
                            sourceTitle = exploreState.displayQuery.ifBlank {
                                if (exploreState.isCrossSearch) "All Sources" else settings.activeBooru.label
                            },
                            fromExplore = exploreState.formatFilter == com.r34browser.app.data.model.FormatFilter.ALL
                        )
                        navController.navigate(Routes.VIEWER)
                    },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onDownloadPost = { viewModel.downloadPost(it) },
                    onBatchFavorite = { viewModel.addMultipleToFavorites(it) },
                    onBatchDownload = { viewModel.downloadMultiplePosts(it) },
                    onBatchAddToCollection = { posts, colId, colName ->
                        viewModel.addMultipleToCollection(posts, colId, colName)
                    },
                    onSortChange = { viewModel.setSortMode(it) },
                    onMediaFilterChange = { viewModel.setMediaFilter(it) },
                    onFormatFilterChange = { viewModel.setFormatFilter(it) },
                    onToggleLayout = {
                        val next = if (settings.layoutMode == LayoutMode.GRID) LayoutMode.FEED else LayoutMode.GRID
                        viewModel.setLayoutMode(next)
                    },
                    onOpenApiSetup = { navController.navigate(Routes.API_HELPER) },
                    onOpenWebMode = { navController.navigate(Routes.WEB) }
                )
            }

            composable(Routes.DOUJINS) {
                DoujinScreen(
                    state = doujinState,
                    activeSource = settings.activeDoujinSource,
                    activeLanguage = settings.doujinLanguage,
                    activeSort = settings.doujinSort,
                    favoriteKeys = if (isDecoySafeMode) emptySet() else doujinFavoriteKeys,
                    downloadedKeys = if (isDecoySafeMode) emptySet() else downloadedDoujinKeys,
                    progressMap = if (isDecoySafeMode) emptyMap() else doujinProgressMap,
                    onSourceChange = { viewModel.setActiveDoujinSource(it) },
                    onLanguageChange = { viewModel.setDoujinLanguage(it) },
                    onSortChange = { viewModel.setDoujinSort(it) },
                    onSearchSubmit = { viewModel.loadDoujins(reset = true, customQuery = it) },
                    onRefresh = { viewModel.loadDoujins(reset = true, isPullToRefresh = true) },
                    onLoadMore = { viewModel.loadDoujins(reset = false) },
                    onOpenDoujin = { summary ->
                        viewModel.openDoujin(summary)
                        navController.navigate(Routes.DOUJIN_READER)
                    },
                    onOpenCloudflareWebView = { url ->
                        viewModel.setCloudflareWebUrl(url)
                        navController.navigate(Routes.CLOUDFLARE_WEB)
                    }
                )
            }

            composable(Routes.DOUJIN_READER) {
                val activeKey = doujinReaderState.summary?.uniqueKey
                val activeDl = activeDownloadTasks.firstOrNull { it.key == activeKey }
                DoujinReaderScreen(
                    detail = doujinReaderState.detail,
                    isLoading = doujinReaderState.isLoading,
                    errorMessage = doujinReaderState.errorMessage,
                    cloudflareUrl = doujinReaderState.cloudflareUrl,
                    initialPage = doujinReaderState.initialPage,
                    readingMode = settings.readingMode,
                    isFavorite = activeKey != null && doujinFavoriteKeys.contains(activeKey),
                    isDownloaded = activeKey != null && downloadedDoujinKeys.contains(activeKey),
                    activeDownload = activeDl,
                    volumeKeyEvents = viewModel.volumeKeyEvents,
                    onResolvePageUrl = { viewModel.resolveDoujinPageUrl(it) },
                    onSetReadingMode = { viewModel.setReadingMode(it) },
                    onPageChanged = { page, total ->
                        if (activeKey != null) viewModel.saveDoujinProgress(activeKey, page, total)
                    },
                    onToggleFavorite = { viewModel.toggleDoujinFavorite(it) },
                    onDownloadDoujin = { viewModel.downloadDoujinOffline(it) },
                    onSearchTagInDoujins = { tag ->
                        viewModel.loadDoujins(reset = true, customQuery = tag)
                        navController.popBackStack(Routes.DOUJINS, inclusive = false)
                    },
                    onOpenCloudflare = { url ->
                        viewModel.setCloudflareWebUrl(url)
                        navController.navigate(Routes.CLOUDFLARE_WEB)
                    },
                    onRetry = { viewModel.retryOpenDoujin() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.REELS) {
                ReelsScreen(
                    state = reelsState,
                    okHttpClient = viewModel.okHttpClient,
                    favoriteIds = if (isDecoySafeMode) emptySet() else favoriteIds,
                    downloadingIds = downloadingIds,
                    downloadedIds = if (isDecoySafeMode) emptySet() else downloadedIds,
                    muteByDefault = settings.muteVideosByDefault,
                    volumeKeyEvents = viewModel.volumeKeyEvents,
                    onLoadMore = { viewModel.loadReels(reset = false) },
                    onRefresh = { viewModel.loadReels(reset = true) },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onDownloadPost = { viewModel.downloadPost(it) },
                    onCaptureSnapshot = { post, posMs -> viewModel.captureVideoSnapshot(post, posMs) },
                    onSearchTag = { tag ->
                        viewModel.searchSingleTag(tag)
                        navController.popBackStack(Routes.EXPLORE, inclusive = false)
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SEARCH) {
                val searchSourceLabel = when {
                    exploreState.isCrossSearch -> "All Sources"
                    settings.activeBooru == com.r34browser.app.data.model.BooruSource.REDDIT -> "r/${settings.activeSubreddit}"
                    else -> settings.activeBooru.label
                }
                val isFreeTextSource = exploreState.isCrossSearch || settings.activeBooru in setOf(
                    com.r34browser.app.data.model.BooruSource.REDGIFS,
                    com.r34browser.app.data.model.BooruSource.REDDIT,
                    com.r34browser.app.data.model.BooruSource.KEMONO,
                    com.r34browser.app.data.model.BooruSource.COOMER
                )
                SearchScreen(
                    activeSourceLabel = searchSourceLabel,
                    useUnderscoreTags = !isFreeTextSource,
                    isRedGifsSource = !exploreState.isCrossSearch && settings.activeBooru == com.r34browser.app.data.model.BooruSource.REDGIFS,
                    initialTags = exploreState.queryTags,
                    suggestions = suggestions,
                    isLoadingSuggestions = isLoadingSuggestions,
                    savedSearches = if (isDecoySafeMode) emptyList() else savedSearches,
                    searchHistory = if (isDecoySafeMode) emptyList() else searchHistory,
                    onQueryInputChange = { viewModel.requestAutocomplete(it) },
                    onExecuteSearch = { tags ->
                        viewModel.clearAutocomplete()
                        viewModel.applySearchTags(tags)
                        navController.popBackStack(Routes.EXPLORE, inclusive = false)
                    },
                    onSaveSearch = { query -> viewModel.saveSearch(query, query) },
                    onDeleteSavedSearch = { viewModel.deleteSavedSearch(it) },
                    onDeleteHistoryItem = { viewModel.deleteSearchHistoryItem(it) },
                    onClearHistory = { viewModel.clearSearchHistory() },
                    onBack = {
                        viewModel.clearAutocomplete()
                        navController.popBackStack()
                    }
                )
            }

            composable(Routes.LIBRARY) {
                LibraryScreen(
                    favorites = if (isDecoySafeMode) emptyList() else favorites,
                    favoriteIds = if (isDecoySafeMode) emptySet() else favoriteIds,
                    downloadedIds = if (isDecoySafeMode) emptySet() else downloadedIds,
                    doujinFavorites = if (isDecoySafeMode) emptyList() else doujinFavorites,
                    downloadedDoujinKeys = if (isDecoySafeMode) emptySet() else downloadedDoujinKeys,
                    doujinProgressMap = if (isDecoySafeMode) emptyMap() else doujinProgressMap,
                    collections = if (isDecoySafeMode) emptyList() else collections,
                    viewHistory = if (isDecoySafeMode) emptyList() else viewHistory,
                    gridColumns = settings.gridColumns,
                    isImportingFavorites = isImportingFavorites,
                    observeCollectionPosts = { viewModel.observePostsInCollection(it) },
                    onOpenPost = { list, idx, title ->
                        viewModel.openViewer(list, idx, title, fromExplore = false)
                        navController.navigate(Routes.VIEWER)
                    },
                    onOpenDoujin = { summary ->
                        viewModel.openDoujin(summary)
                        navController.navigate(Routes.DOUJIN_READER)
                    },
                    onCreateCollection = { viewModel.createCollection(it) },
                    onDeleteCollection = { viewModel.deleteCollection(it) },
                    onDownloadCollection = { viewModel.downloadMultiplePosts(it) },
                    onPlayVideosAsReels = { posts, title ->
                        if (viewModel.openReelsPlaylist(posts, title)) {
                            navController.navigate(Routes.REELS)
                        }
                    },
                    onImportAccountFavorites = { viewModel.importRule34AccountFavorites() },
                    onClearHistory = { viewModel.clearViewHistory() }
                )
            }

            composable(Routes.DOWNLOADS) {
                DownloadsScreen(
                    downloadedMedia = if (isDecoySafeMode) emptyList() else downloadedMedia,
                    downloadedDoujins = if (isDecoySafeMode) emptyList() else downloadedDoujins,
                    activeTasks = activeDownloadTasks,
                    gridColumns = settings.gridColumns,
                    onRefreshScan = { viewModel.syncExistingDownloads() },
                    onOpenMedia = { list, idx ->
                        viewModel.openViewer(list, idx, "Downloads", fromExplore = false)
                        navController.navigate(Routes.VIEWER)
                    },
                    onOpenOfflineDoujin = { entity ->
                        viewModel.openOfflineDoujin(entity)
                        navController.navigate(Routes.DOUJIN_READER)
                    },
                    onDeleteDoujin = { viewModel.deleteOfflineDoujin(it) }
                )
            }

            composable(Routes.WEB) {
                WebModeScreen(
                    apiHelperMode = false,
                    onCredentialsDetected = { uid, key -> viewModel.saveApiCredentials(uid, key) },
                    onMessage = { viewModel.showMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.API_HELPER) {
                WebModeScreen(
                    apiHelperMode = true,
                    onCredentialsDetected = { uid, key ->
                        viewModel.saveApiCredentials(uid, key, reloadAfter = true)
                        navController.popBackStack()
                    },
                    onMessage = { viewModel.showMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.CLOUDFLARE_WEB) {
                WebModeScreen(
                    apiHelperMode = false,
                    initialUrl = cloudflareWebUrl,
                    cloudflareVerifyMode = true,
                    onCredentialsDetected = { _, _ -> },
                    onMessage = { viewModel.showMessage(it) },
                    onBack = {
                        navController.popBackStack()
                        viewModel.onCloudflareVerificationDone()
                    }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    settings = settings,
                    storageBreakdown = if (isDecoySafeMode) com.r34browser.app.data.model.StorageBreakdown(cacheBytes = storageBreakdown.cacheBytes) else storageBreakdown,
                    isDecoySafeMode = isDecoySafeMode,
                    isImportingFavorites = isImportingFavorites,
                    onSaveApiCredentials = { uid, key -> viewModel.saveApiCredentials(uid, key) },
                    onSaveGelbooruCredentials = { uid, key -> viewModel.saveGelbooruCredentials(uid, key) },
                    onTestConnection = { uid, key -> viewModel.testApiConnection(uid, key) },
                    onImportAccountFavorites = { viewModel.importRule34AccountFavorites() },
                    onOpenApiWebHelper = { navController.navigate(Routes.API_HELPER) },
                    onOpenWebMode = { navController.navigate(Routes.WEB) },
                    onAddBlacklistTag = { viewModel.addBlacklistTag(it) },
                    onRemoveBlacklistTag = { viewModel.removeBlacklistTag(it) },
                    onSetGridColumns = { viewModel.setGridColumns(it) },
                    onSetLayoutMode = { viewModel.setLayoutMode(it) },
                    onSetAccentTheme = { viewModel.setAccentTheme(it) },
                    onSetPureAmoledBlack = { viewModel.setPureAmoledBlack(it) },
                    onSetDataSaver = { viewModel.setDataSaver(it) },
                    onSetAutoPlayVideos = { viewModel.setAutoPlayVideos(it) },
                    onSetMuteVideos = { viewModel.setMuteVideosByDefault(it) },
                    onSetGridVideoPreview = { viewModel.setGridVideoPreview(it) },
                    onSetGridVideoPreviewWifiOnly = { viewModel.setGridVideoPreviewWifiOnly(it) },
                    onSetUseDohDns = { viewModel.setUseDohDns(it) },
                    onSetRecordHistory = { viewModel.setRecordHistory(it) },
                    onSetBiometricLock = { viewModel.setBiometricLock(it) },
                    onSetPrivacyScreen = { viewModel.setPrivacyScreen(it) },
                    onSetHideFromGallery = { viewModel.setHideFromGallery(it) },
                    onSetDiscreetIcon = { viewModel.setDiscreetIcon(it) },
                    onSetShowWebMode = { viewModel.setShowWebMode(it) },
                    onSetVolumeButtonNav = { viewModel.setVolumeButtonNav(it) },
                    onSetPanicShake = { viewModel.setPanicShakeEnabled(it) },
                    onSaveVaultPins = { real, decoy, keepDecoy -> viewModel.setVaultPins(real, decoy, keepDecoy) },
                    onRecordPinFailure = { viewModel.recordPinFailure() },
                    onClearPinFailures = { viewModel.clearPinFailures() },
                    availableUpdate = availableUpdate,
                    updateInstallState = updateInstallState,
                    onCheckGithubUpdate = { viewModel.checkForGithubUpdate() },
                    onDownloadAndInstallUpdate = { info, _ -> viewModel.downloadAndInstallUpdate(info) },
                    onInstallReadyApk = { file, _ -> viewModel.launchReadyUpdateInstall(file) },
                    onSetDefaultMinScore = { viewModel.setDefaultMinScore(it) },
                    onExportBackup = { viewModel.exportBackupToUri(it) },
                    onImportBackup = { viewModel.importBackupFromUri(it) },
                    onClearCache = { viewModel.clearMediaCache() },
                    onDeleteLargestDownloads = { viewModel.deleteLargestDownloads() },
                    onDeleteOldDownloads = { viewModel.deleteOldDownloads() },
                    onClearAllOfflineDoujins = { viewModel.clearAllOfflineDoujins() }
                )
            }

            composable(Routes.VIEWER) {
                ViewerScreen(
                    viewerContext = viewerContext,
                    settings = settings,
                    okHttpClient = viewModel.okHttpClient,
                    favoriteIds = if (isDecoySafeMode) emptySet() else favoriteIds,
                    downloadingIds = downloadingIds,
                    downloadedIds = if (isDecoySafeMode) emptySet() else downloadedIds,
                    collections = if (isDecoySafeMode) emptyList() else collections,
                    commentsMap = commentsMap,
                    notesMap = notesMap,
                    tagCategoryCache = tagCategoryCache,
                    loadingCommentsPostId = loadingCommentsPostId,
                    volumeKeyEvents = viewModel.volumeKeyEvents,
                    observeCollectionIdsForPost = { viewModel.observeCollectionIdsForPost(it) },
                    onPageChanged = { post -> viewModel.recordPostView(post) },
                    onRequestMorePosts = { viewModel.loadPosts(reset = false) },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onTogglePostInCollection = { post, colId, inCol ->
                        viewModel.togglePostInCollection(post, colId, inCol)
                    },
                    onCreateCollection = { viewModel.createCollection(it) },
                    onDownloadPost = { viewModel.downloadPost(it) },
                    onCaptureSnapshot = { post, posMs -> viewModel.captureVideoSnapshot(post, posMs) },
                    onDeletePrivateFile = { viewModel.deleteDownloadedPost(it) },
                    onPrepareShareMedia = { viewModel.prepareShareableMedia(it) },
                    onLoadPostDetails = { viewModel.loadPostDetails(it) },
                    onSearchTag = { tag ->
                        viewModel.searchSingleTag(tag)
                        navController.popBackStack(Routes.EXPLORE, inclusive = false)
                    },
                    onAddTagToSearch = { tag ->
                        viewModel.addTagToCurrentSearch(tag)
                        navController.popBackStack(Routes.EXPLORE, inclusive = false)
                    },
                    onFollowCreator = { src, query, label -> viewModel.toggleFollowCreator(src, query, label) },
                    onBlacklistTag = { tag -> viewModel.addBlacklistTag(tag) },
                    onShowMessage = { viewModel.showMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }
            }
        }
    }
}
