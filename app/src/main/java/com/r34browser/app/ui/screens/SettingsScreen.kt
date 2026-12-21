package com.r34browser.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.BuildConfig
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.AppReleaseUpdate
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    cacheSizeBytes: Long,
    isImportingFavorites: Boolean,
    onSaveApiCredentials: (String, String) -> Unit,
    onSaveGelbooruCredentials: (String, String) -> Unit,
    onTestConnection: suspend (String, String) -> Result<Int>,
    onImportAccountFavorites: () -> Unit,
    onOpenApiWebHelper: () -> Unit,
    onOpenWebMode: () -> Unit,
    onAddBlacklistTag: (String) -> Unit,
    onRemoveBlacklistTag: (String) -> Unit,
    onSetGridColumns: (Int) -> Unit,
    onSetLayoutMode: (LayoutMode) -> Unit,
    onSetAccentTheme: (AccentTheme) -> Unit,
    onSetPureAmoledBlack: (Boolean) -> Unit,
    onSetDataSaver: (Boolean) -> Unit,
    onSetAutoPlayVideos: (Boolean) -> Unit,
    onSetMuteVideos: (Boolean) -> Unit,
    onSetRecordHistory: (Boolean) -> Unit,
    onSetBiometricLock: (Boolean) -> Unit,
    onSetPrivacyScreen: (Boolean) -> Unit,
    onSetHideFromGallery: (Boolean) -> Unit,
    onSetDiscreetIcon: (Boolean) -> Unit,
    onSetShowWebMode: (Boolean) -> Unit,
    onSetVolumeButtonNav: (Boolean) -> Unit,
    onSetPanicShake: (Boolean) -> Unit,
    onSaveVaultPins: (String, String) -> Unit,
    onCheckGithubUpdate: suspend () -> Result<AppReleaseUpdate>,
    onSetDefaultMinScore: (Int) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onClearCache: () -> Unit
) {
    val context = LocalContext.current
    var userIdInput by remember(settings.userId) { mutableStateOf(settings.userId) }
    var apiKeyInput by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var gelUserIdInput by remember(settings.gelbooruUserId) { mutableStateOf(settings.gelbooruUserId) }
    var gelApiKeyInput by remember(settings.gelbooruApiKey) { mutableStateOf(settings.gelbooruApiKey) }
    var realPinInput by remember(settings.customPin) { mutableStateOf(settings.customPin) }
    var decoyPinInput by remember(settings.decoyPin) { mutableStateOf(settings.decoyPin) }
    var smartPasteInput by remember { mutableStateOf("") }
    var blacklistInput by remember { mutableStateOf("") }
    var isTesting by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppReleaseUpdate?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        item {
            Text("Paramètres", style = MaterialTheme.typography.titleLarge)
            Text(
                "100% gratuit • Sans pub • Sans abonnement",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Section 1: API Rule34
        item {
            SettingsCard(title = "Clé API Rule34 (gratuite)", icon = Icons.Default.Key) {
                Text(
                    text = "rule34.xxx demande un User ID + une clé API gratuits (dans Account → Options tout en bas). Tu peux les récupérer en 1 clic ou les coller ici.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenApiWebHelper,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Récupérer (Web)", fontSize = 12.sp)
                    }
                    if (settings.showWebMode) {
                        OutlinedButton(
                            onClick = onOpenWebMode,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mode Web", fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = smartPasteInput,
                    onValueChange = { pasted ->
                        smartPasteInput = pasted
                        val parsed = SettingsRepository.parseCredentialsString(pasted)
                        if (parsed != null) {
                            userIdInput = parsed.first
                            apiKeyInput = parsed.second
                            smartPasteInput = ""
                            onSaveApiCredentials(parsed.first, parsed.second)
                            testStatus = "Identifiants détectés et enregistrés !"
                        }
                    },
                    label = { Text("Collage rapide (&api_key=...&user_id=...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = userIdInput,
                    onValueChange = { userIdInput = it },
                    label = { Text("User ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onSaveApiCredentials(userIdInput, apiKeyInput) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Enregistrer")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isTesting = true
                                testStatus = null
                                val res = onTestConnection(userIdInput, apiKeyInput)
                                isTesting = false
                                testStatus = res.fold(
                                    onSuccess = { count -> "Connexion réussie ($count posts reçus) !" },
                                    onFailure = { err -> "Échec : ${err.message}" }
                                )
                            }
                        },
                        enabled = !isTesting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Tester l'API")
                        }
                    }
                }

                testStatus?.let { status ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (status.startsWith("Échec")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status.startsWith("Échec")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                OutlinedButton(
                    onClick = onImportAccountFavorites,
                    enabled = !isImportingFavorites,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (isImportingFavorites) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Importation en cours...")
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importer mes favoris rule34.xxx", fontSize = 12.sp)
                    }
                }
            }
        }

        // Optional Gelbooru API Key section
        item {
            SettingsCard(title = "Clé API Gelbooru (optionnelle)", icon = Icons.Default.Key) {
                Text(
                    "Danbooru, e621 et Realbooru fonctionnent sans clé. Si tu utilises Gelbooru, tu peux renseigner ta clé gratuite ici.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = gelUserIdInput,
                    onValueChange = { gelUserIdInput = it },
                    label = { Text("Gelbooru User ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gelApiKeyInput,
                    onValueChange = { gelApiKeyInput = it },
                    label = { Text("Gelbooru API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onSaveGelbooruCredentials(gelUserIdInput, gelApiKeyInput) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Enregistrer Gelbooru")
                }
            }
        }

        // Section 2: Appearance & AMOLED Theme
        item {
            SettingsCard(title = "Thème & Apparence Samsung", icon = Icons.Default.Palette) {
                Text("Couleur d'accentuation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AccentTheme.entries.forEach { accent ->
                        FilterChip(
                            selected = settings.accentTheme == accent,
                            onClick = { onSetAccentTheme(accent) },
                            label = { Text(accent.label, fontSize = 12.sp) }
                        )
                    }
                }
                ToggleRow(
                    title = "Noir AMOLED pur (#000000)",
                    subtitle = "Éteint complètement les pixels noirs sur l'écran OLED Samsung",
                    checked = settings.pureAmoledBlack,
                    onCheckedChange = onSetPureAmoledBlack
                )
            }
        }

        // Section 2: Display & Media
        item {
            SettingsCard(title = "Affichage & Médias", icon = Icons.Default.Tune) {
                Text("Mode d'affichage", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LayoutMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.layoutMode == mode,
                            onClick = { onSetLayoutMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Text("Colonnes en mode Grille", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4).forEach { cols ->
                        FilterChip(
                            selected = settings.gridColumns == cols,
                            onClick = { onSetGridColumns(cols) },
                            label = { Text("$cols col.") }
                        )
                    }
                }

                Text("Score minimum par défaut", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 20, 50, 100).forEach { score ->
                        FilterChip(
                            selected = settings.defaultMinScore == score,
                            onClick = { onSetDefaultMinScore(score) },
                            label = { Text(if (score == 0) "Tous" else "$score+") }
                        )
                    }
                }

                ToggleRow(
                    title = "Économie de données",
                    subtitle = "Charge la version optimisée (Sample) avant le fichier HD",
                    checked = settings.dataSaver,
                    onCheckedChange = onSetDataSaver
                )
                ToggleRow(
                    title = "Lecture automatique des vidéos",
                    subtitle = "Démarre les vidéos automatiquement dans la visionneuse",
                    checked = settings.autoPlayVideos,
                    onCheckedChange = onSetAutoPlayVideos
                )
                ToggleRow(
                    title = "Vidéos en muet par défaut",
                    subtitle = "Coupe le son à l'ouverture d'une vidéo",
                    checked = settings.muteVideosByDefault,
                    onCheckedChange = onSetMuteVideos
                )
                ToggleRow(
                    title = "Navigation boutons Volume (+ / −)",
                    subtitle = "Change de post, de Reel ou de page manga avec les boutons volume du Samsung",
                    checked = settings.volumeButtonNav,
                    onCheckedChange = onSetVolumeButtonNav
                )
                ToggleRow(
                    title = "Afficher le Mode Web",
                    subtitle = "Affiche ou masque les boutons du navigateur Web intégré dans l'application",
                    checked = settings.showWebMode,
                    onCheckedChange = onSetShowWebMode
                )
            }
        }

        // Section 3: Blacklist
        item {
            SettingsCard(title = "Blacklist de tags", icon = Icons.Default.Close) {
                Text(
                    "Ces tags sont automatiquement masqués de tes recherches (sauf si tu les recherches explicitement).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = blacklistInput,
                        onValueChange = { blacklistInput = it },
                        placeholder = { Text("Ajouter un tag à masquer...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (blacklistInput.isNotBlank()) {
                                onAddBlacklistTag(blacklistInput.replace(" ", "_"))
                                blacklistInput = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Ajouter", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (settings.blacklist.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        settings.blacklist.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { onRemoveBlacklistTag(tag) },
                                label = { Text("-$tag", fontSize = 12.sp) },
                                trailingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = "Retirer", modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }
            }
        }

        // Section 4: Privacy & Samsung features
        item {
            SettingsCard(title = "Confidentialité & Samsung", icon = Icons.Default.Lock) {
                ToggleRow(
                    title = "Verrouillage biométrique / PIN",
                    subtitle = "Demande ton empreinte digitale Samsung ou code à l'ouverture",
                    checked = settings.biometricLock,
                    onCheckedChange = onSetBiometricLock
                )
                ToggleRow(
                    title = "Écran discret (Apps récentes)",
                    subtitle = "Masque l'aperçu de l'application dans le multitâche et bloque les captures",
                    checked = settings.privacyScreen,
                    onCheckedChange = onSetPrivacyScreen
                )
                ToggleRow(
                    title = "Téléchargements privés (.nomedia)",
                    subtitle = "N'affiche pas les fichiers téléchargés dans la Galerie Samsung (visibles dans Bibliothèque → Hors-ligne)",
                    checked = settings.hideFromGallery,
                    onCheckedChange = onSetHideFromGallery
                )
                ToggleRow(
                    title = "Icône discrète (« Notes »)",
                    subtitle = "Remplace l'icône et le nom sur l'écran d'accueil Samsung par « Notes »",
                    checked = settings.discreetIcon,
                    onCheckedChange = onSetDiscreetIcon
                )
                ToggleRow(
                    title = "Geste Panique (Secouer le téléphone)",
                    subtitle = "Secoue fermement ton Samsung pour verrouiller/masquer immédiatement l'application",
                    checked = settings.panicShakeEnabled,
                    onCheckedChange = onSetPanicShake
                )
                ToggleRow(
                    title = "Enregistrer l'historique",
                    subtitle = "Conserve la liste des derniers posts consultés",
                    checked = settings.recordHistory,
                    onCheckedChange = onSetRecordHistory
                )

                Text(
                    "Coffre-fort / Double PIN (optionnel)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Définis un code PIN principal, et optionnellement un code leurre qui ouvre une session vide en mode SFW (Safe).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = realPinInput,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) realPinInput = it },
                        label = { Text("PIN principal") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = decoyPinInput,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) decoyPinInput = it },
                        label = { Text("PIN leurre (Safe)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = { onSaveVaultPins(realPinInput, decoyPinInput) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (realPinInput.isBlank()) "Désactiver le code PIN" else "Enregistrer les codes PIN")
                }
            }
        }

        // GitHub Release Auto-Updater card
        item {
            SettingsCard(title = "Mises à jour (GitHub)", icon = Icons.Default.SystemUpdate) {
                Text(
                    text = "Version installée : v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Button(
                    onClick = {
                        scope.launch {
                            isCheckingUpdate = true
                            updateError = null
                            val res = onCheckGithubUpdate()
                            isCheckingUpdate = false
                            res.onSuccess { info -> updateInfo = info }
                                .onFailure { err -> updateError = err.message }
                        }
                    },
                    enabled = !isCheckingUpdate,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (isCheckingUpdate) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Vérification...")
                    } else {
                        Text("Vérifier les mises à jour sur GitHub")
                    }
                }
                updateError?.let { err ->
                    Text("Erreur : $err", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                updateInfo?.let { info ->
                    if (info.isNewer) {
                        Text(
                            text = "Nouvelle version disponible : ${info.tagName} !",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        OutlinedButton(
                            onClick = {
                                val target = info.apkDownloadUrl ?: info.htmlUrl
                                if (target.isNotBlank()) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Télécharger ${info.tagName} (APK)")
                        }
                    } else {
                        Text(
                            text = "Tu es déjà sur la dernière version (${info.tagName}) !",
                            color = MaterialTheme.colorScheme.secondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // Section 5: Backup Export / Import
        item {
            SettingsCard(title = "Sauvegarde (Favoris & Collections)", icon = Icons.Default.Save) {
                Text(
                    "Exporte tes favoris, collections, recherches sauvegardées et blacklist dans un fichier JSON pour ne rien perdre si tu changes de téléphone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { exportLauncher.launch("r34browser_backup.json") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exporter", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importer", fontSize = 12.sp)
                    }
                }
            }
        }

        // Section 5: Cache & Storage
        item {
            SettingsCard(title = "Stockage & Cache", icon = Icons.Default.DeleteSweep) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Cache des miniatures & images", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = formatFileSize(cacheSizeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedButton(onClick = onClearCache) {
                        Text("Vider le cache")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes o"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f Ko".format(kb)
    val mb = kb / 1024.0
    return "%.1f Mo".format(mb)
}
