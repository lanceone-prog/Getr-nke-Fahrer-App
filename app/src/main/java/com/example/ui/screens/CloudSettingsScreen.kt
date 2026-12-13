package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CloudConfig
import com.example.data.model.CloudFileItem
import com.example.data.model.CloudFolderType
import com.example.data.model.CloudMode
import com.example.data.model.CloudPreset
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.EmeraldDone
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TealPfand

@Composable
fun CloudSettingsScreen(
    cloudConfig: CloudConfig,
    isBusy: Boolean,
    cloudImportFiles: List<CloudFileItem>,
    cloudExportFiles: List<CloudFileItem>,
    cloudStatusMessage: String?,
    cloudPreviewTitle: String?,
    cloudPreviewContent: String?,
    onBack: () -> Unit,
    onSaveConfig: (CloudConfig, String?, Boolean) -> Unit,
    onTestConnection: (CloudConfig, String?) -> Unit,
    onCreateWebDavFolders: (CloudConfig, String?) -> Unit,
    onRefreshFiles: (CloudFolderType, CloudConfig?, String?) -> Unit,
    onImportPfandFromCloudFile: (CloudFileItem) -> Unit,
    onPreviewCloudFile: (CloudFileItem) -> Unit,
    onDismissPreview: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val palette = LocalLogisticsPalette.current

    var mode by remember(cloudConfig.mode) { mutableStateOf(cloudConfig.mode) }
    var preset by remember(cloudConfig.preset) { mutableStateOf(cloudConfig.preset) }
    var webDavUrl by remember(cloudConfig.webDavBaseUrl) { mutableStateOf(cloudConfig.webDavBaseUrl) }
    var username by remember(cloudConfig.username) { mutableStateOf(cloudConfig.username) }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var clearSecretFlag by remember { mutableStateOf(false) }
    var importFolder by remember(cloudConfig.importFolder) { mutableStateOf(cloudConfig.importFolder) }
    var exportFolder by remember(cloudConfig.exportFolder) { mutableStateOf(cloudConfig.exportFolder) }
    var safImportUri by remember(cloudConfig.safImportTreeUri) { mutableStateOf(cloudConfig.safImportTreeUri) }
    var safImportLabel by remember(cloudConfig.safImportLabel) { mutableStateOf(cloudConfig.safImportLabel) }
    var safExportUri by remember(cloudConfig.safExportTreeUri) { mutableStateOf(cloudConfig.safExportTreeUri) }
    var safExportLabel by remember(cloudConfig.safExportLabel) { mutableStateOf(cloudConfig.safExportLabel) }
    var autoUploadExport by remember(cloudConfig.autoUploadExport) { mutableStateOf(cloudConfig.autoUploadExport) }

    var activeBrowserFolder by remember { mutableStateOf(CloudFolderType.IMPORT) }
    var confirmPfandImportFile by remember { mutableStateOf<CloudFileItem?>(null) }

    fun buildDraftConfig(): CloudConfig = CloudConfig(
        mode = mode,
        preset = preset,
        webDavBaseUrl = webDavUrl.trim(),
        username = username.trim(),
        hasStoredSecret = cloudConfig.hasStoredSecret && !clearSecretFlag,
        importFolder = importFolder.trim().trim('/'),
        exportFolder = exportFolder.trim().trim('/'),
        safImportTreeUri = safImportUri,
        safImportLabel = safImportLabel,
        safExportTreeUri = safExportUri,
        safExportLabel = safExportLabel,
        autoUploadExport = autoUploadExport
    )

    val safImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            safImportUri = uri.toString()
            safImportLabel = extractReadableFolderLabel(uri)
            mode = CloudMode.SAF_FOLDER
            onSaveConfig(buildDraftConfig(), null, false)
        }
    }

    val safExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            safExportUri = uri.toString()
            safExportLabel = extractReadableFolderLabel(uri)
            mode = CloudMode.SAF_FOLDER
            onSaveConfig(buildDraftConfig(), null, false)
        }
    }

    LaunchedEffect(cloudConfig.mode, cloudConfig.safImportTreeUri, cloudConfig.safExportTreeUri) {
        if (cloudConfig.mode == CloudMode.SAF_FOLDER && cloudConfig.canImport) {
            onRefreshFiles(CloudFolderType.IMPORT, cloudConfig, null)
        }
    }

    if (cloudPreviewTitle != null && cloudPreviewContent != null) {
        AlertDialog(
            onDismissRequest = onDismissPreview,
            title = { Text(cloudPreviewTitle, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = cloudPreviewContent.take(6000),
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissPreview) {
                    Text("Schließen")
                }
            }
        )
    }

    confirmPfandImportFile?.let { file ->
        AlertDialog(
            onDismissRequest = { confirmPfandImportFile = null },
            title = { Text("Pfandkatalog aus Cloud übernehmen?") },
            text = {
                Text(
                    "Die Datei „${file.name}“ wird aus der Cloud geladen und ersetzt den lokalen Pfandkatalog " +
                        "(Format softdrink2000_pfand_v1)."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onImportPfandFromCloudFile(file)
                    confirmPfandImportFile = null
                }) {
                    Text("Jetzt importieren")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPfandImportFile = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    val displayedFiles = when (activeBrowserFolder) {
        CloudFolderType.IMPORT -> cloudImportFiles
        CloudFolderType.EXPORT -> cloudExportFiles
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        // Status-Übersicht
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (palette.isHighContrast) 2.dp else 1.dp,
                        color = if (cloudConfig.isConfigured) {
                            EmeraldDone.copy(alpha = 0.5f)
                        } else {
                            palette.glassBorder
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (cloudConfig.isConfigured) {
                                    EmeraldDone.copy(alpha = 0.16f)
                                } else {
                                    CobaltPrimary.copy(alpha = 0.14f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                cloudConfig.mode == CloudMode.OFF -> Icons.Rounded.CloudOff
                                cloudConfig.isConfigured -> Icons.Rounded.CloudDone
                                else -> Icons.Rounded.Cloud
                            },
                            contentDescription = null,
                            tint = if (cloudConfig.isConfigured) EmeraldDone else CobaltPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cloud-Austausch (Import & Export)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (cloudConfig.mode) {
                                CloudMode.OFF -> "Nur lokal aktiv – aktiviere WebDAV oder einen Cloud-Ordner für Dateiabruf."
                                CloudMode.WEBDAV -> if (cloudConfig.webDavBaseUrl.isNotBlank()) {
                                    "WebDAV aktiv · Import: /${cloudConfig.importFolder} · Export: /${cloudConfig.exportFolder}"
                                } else {
                                    "WebDAV gewählt – bitte HTTPS-URL eintragen."
                                }
                                CloudMode.SAF_FOLDER -> "Cloud-Ordner aktiv · Import: ${cloudConfig.safImportLabel.ifBlank { "nicht gewählt" }} · Export: ${cloudConfig.safExportLabel.ifBlank { "nicht gewählt" }}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Modus-Auswahl
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        if (palette.isHighContrast) 2.dp else 1.dp,
                        palette.glassBorder,
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Cloud-Anbindung wählen",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CloudMode.entries.forEach { entry ->
                            FilterChip(
                                selected = mode == entry,
                                onClick = { mode = entry },
                                label = { Text(entry.label) },
                                modifier = Modifier.testTag("cloud_mode_${entry.name.lowercase()}")
                            )
                        }
                    }

                    if (mode == CloudMode.OFF) {
                        Button(
                            onClick = { onSaveConfig(buildDraftConfig(), null, false) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("cloud_save_off_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Deaktivierung speichern")
                        }
                    }
                }
            }
        }

        // WebDAV-Konfiguration
        if (mode == CloudMode.WEBDAV) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            if (palette.isHighContrast) 2.dp else 1.dp,
                            palette.glassBorder,
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "2. WebDAV-Cloud konfigurieren",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CloudPreset.entries.forEach { itemPreset ->
                                FilterChip(
                                    selected = preset == itemPreset,
                                    onClick = { preset = itemPreset },
                                    label = { Text(itemPreset.displayName) },
                                    modifier = Modifier.testTag("cloud_preset_${itemPreset.name.lowercase()}")
                                )
                            }
                        }
                        Text(
                            text = "${preset.description}\nBeispiel: ${preset.urlHint}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = webDavUrl,
                            onValueChange = { webDavUrl = it },
                            label = { Text("WebDAV-Basis-URL (https://...)") },
                            placeholder = { Text(preset.urlHint) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cloud_webdav_url_input")
                        )

                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Benutzername") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cloud_webdav_user_input")
                        )

                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = {
                                passwordInput = it
                                clearSecretFlag = false
                            },
                            label = {
                                Text(
                                    if (cloudConfig.hasStoredSecret && !clearSecretFlag) {
                                        "App-Passwort (verschlüsselt gespeichert – leer lassen zum Behalten)"
                                    } else {
                                        "Passwort / App-Passwort"
                                    }
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Passwort anzeigen"
                                    )
                                }
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cloud_webdav_password_input")
                        )

                        if (cloudConfig.hasStoredSecret && !clearSecretFlag) {
                            TextButton(
                                onClick = {
                                    passwordInput = ""
                                    clearSecretFlag = true
                                }
                            ) {
                                Text("Gespeichertes Passwort entfernen")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = importFolder,
                                onValueChange = { importFolder = it },
                                label = { Text("Import-Ordner") },
                                placeholder = { Text("softdrink/import") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_import_folder_input")
                            )
                            OutlinedTextField(
                                value = exportFolder,
                                onValueChange = { exportFolder = it },
                                label = { Text("Export-Ordner") },
                                placeholder = { Text("softdrink/export") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_export_folder_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Upload beim Tagesabschluss",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Export-Dateien beim Abschließen direkt in den Export-Ordner hochladen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoUploadExport,
                                onCheckedChange = { autoUploadExport = it },
                                modifier = Modifier.testTag("cloud_auto_upload_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSaveConfig(
                                        buildDraftConfig(),
                                        passwordInput.ifEmpty { null },
                                        clearSecretFlag
                                    )
                                    passwordInput = ""
                                    clearSecretFlag = false
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_save_button")
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Speichern")
                            }
                            OutlinedButton(
                                onClick = {
                                    onTestConnection(
                                        buildDraftConfig(),
                                        passwordInput.ifEmpty { null }
                                    )
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_test_button")
                            ) {
                                Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Testen")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onCreateWebDavFolders(
                                    buildDraftConfig(),
                                    passwordInput.ifEmpty { null }
                                )
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cloud_create_folders_button")
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import- & Export-Ordner in Cloud anlegen")
                        }
                    }
                }
            }
        }

        // SAF Cloud-Ordner Konfiguration (Google Drive / OneDrive / Dropbox / Nextcloud App / Lokal)
        if (mode == CloudMode.SAF_FOLDER) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            if (palette.isHighContrast) 2.dp else 1.dp,
                            palette.glassBorder,
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "2. Cloud-Ordner verknüpfen",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Wähle Ordner aus Google Drive, OneDrive, Nextcloud-App, Dropbox oder einem lokalen Sync-Ordner. " +
                                "Die App merkt sich beide Ordner dauerhaft ohne breite Speicherrechte.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FolderPickerRow(
                            title = "Import-Ordner (Touren & Pfandkatalog)",
                            selectedLabel = safImportLabel,
                            buttonLabel = "Ordner wählen",
                            testTag = "cloud_saf_pick_import",
                            onPick = { safImportLauncher.launch(null) },
                            onClear = if (safImportUri.isNotBlank()) {
                                {
                                    safImportUri = ""
                                    safImportLabel = ""
                                    onSaveConfig(buildDraftConfig(), null, false)
                                }
                            } else null
                        )

                        FolderPickerRow(
                            title = "Export-Ordner (Tagesabschluss & Belegerstellung)",
                            selectedLabel = safExportLabel,
                            buttonLabel = "Ordner wählen",
                            testTag = "cloud_saf_pick_export",
                            onPick = { safExportLauncher.launch(null) },
                            onClear = if (safExportUri.isNotBlank()) {
                                {
                                    safExportUri = ""
                                    safExportLabel = ""
                                    onSaveConfig(buildDraftConfig(), null, false)
                                }
                            } else null
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Export beim Tagesabschluss",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Export-Dateien automatisch im verknüpften Export-Ordner ablegen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoUploadExport,
                                onCheckedChange = {
                                    autoUploadExport = it
                                    onSaveConfig(buildDraftConfig(), null, false)
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = { onTestConnection(buildDraftConfig(), null) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cloud_saf_test_button")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ordner-Zugriff prüfen")
                        }
                    }
                }
            }
        }

        // Status-Feedback der letzten Cloud-Aktion
        if (!cloudStatusMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = cloudStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Cloud-Dateibrowser (Import & Export direkt abholbar)
        if (mode != CloudMode.OFF) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "3. Dateien in der Cloud",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = {
                            onRefreshFiles(
                                activeBrowserFolder,
                                buildDraftConfig(),
                                passwordInput.ifEmpty { null }
                            )
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("cloud_refresh_files_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Abrufen")
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudFolderType.entries.forEach { folder ->
                        FilterChip(
                            selected = activeBrowserFolder == folder,
                            onClick = {
                                activeBrowserFolder = folder
                                onRefreshFiles(
                                    folder,
                                    buildDraftConfig(),
                                    passwordInput.ifEmpty { null }
                                )
                            },
                            label = {
                                val count = if (folder == CloudFolderType.IMPORT) {
                                    cloudImportFiles.size
                                } else {
                                    cloudExportFiles.size
                                }
                                Text("${folder.label} ($count)")
                            },
                            modifier = Modifier.testTag("cloud_browser_tab_${folder.name.lowercase()}")
                        )
                    }
                }
            }

            if (displayedFiles.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Keine Dateien geladen",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tippe auf „Abrufen“, um die aktuellen Dateien im ${activeBrowserFolder.label} anzuzeigen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayedFiles, key = { "${it.folderType}_${it.id}" }) { file ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                if (palette.isHighContrast) 2.dp else 1.dp,
                                palette.glassBorder,
                                RoundedCornerShape(14.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = if (file.isJson) TealPfand else CobaltPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatFileSize(file.sizeBytes)} · ${file.lastModified}",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onPreviewCloudFile(file) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Ansehen", maxLines = 1)
                                }
                                if (file.folderType == CloudFolderType.IMPORT && file.isJson) {
                                    Button(
                                        onClick = { confirmPfandImportFile = file },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1.3f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.CloudDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Pfand importieren", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderPickerRow(
    title: String,
    selectedLabel: String,
    buttonLabel: String,
    testTag: String,
    onPick: () -> Unit,
    onClear: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = CobaltPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = selectedLabel.ifBlank { "Noch kein Ordner verknüpft" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onClear != null) {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Ordner entfernen",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            OutlinedButton(
                onClick = onPick,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(buttonLabel, maxLines = 1)
            }
        }
    }
}

/**
 * Wiederverwendbarer Dialog zum direkten Abholen einer JSON-Datei (Tour oder Pfandkatalog)
 * aus dem konfigurierten Cloud-Import-Ordner.
 */
@Composable
fun CloudFilePickerDialog(
    title: String,
    subtitle: String,
    files: List<CloudFileItem>,
    isBusy: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onSelectFile: (CloudFileItem) -> Unit,
    onDismiss: () -> Unit
) {
    val jsonFiles = remember(files) { files.filter { it.isJson } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Lade Cloud-Dateien…")
                    }
                } else if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else if (jsonFiles.isEmpty()) {
                    Text(
                        text = "Keine .json-Dateien im Cloud-Import-Ordner gefunden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        jsonFiles.forEach { file ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectFile(file) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDownload,
                                        contentDescription = null,
                                        tint = TealPfand,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatFileSize(file.sizeBytes)} · ${file.lastModified}",
                                            fontFamily = MonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onRefresh, enabled = !isBusy) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Aktualisieren")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Zurück")
            }
        }
    )
}

private fun extractReadableFolderLabel(treeUri: Uri): String {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
    if (!docId.isNullOrBlank()) {
        val cleaned = docId.substringAfter(':', docId).trim('/')
        if (cleaned.isNotBlank()) return cleaned
    }
    return treeUri.lastPathSegment ?: "Ausgewählter Ordner"
}

private fun formatFileSize(bytes: Long): String = when {
    bytes <= 0L -> "—"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(java.util.Locale.GERMANY, "%.1f KB", bytes / 1024.0)
    else -> String.format(java.util.Locale.GERMANY, "%.2f MB", bytes / (1024.0 * 1024.0))
}
