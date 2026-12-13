package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.CloudConfig
import com.example.data.model.CloudFileItem
import com.example.data.model.FahrerData
import com.example.data.model.PfandArtikel
import com.example.data.model.formatEuro
import com.example.domain.PasswordService
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun AdminAuthDialog(
    hasAdminProvider: suspend () -> Boolean,
    onCreateAdmin: suspend (String) -> Unit,
    onVerifyAdmin: suspend (String) -> Boolean,
    onDismiss: () -> Unit,
    onAuthorized: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var isSetup by remember { mutableStateOf<Boolean?>(null) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        isSetup = !hasAdminProvider()
    }

    val setupMode = isSetup ?: return

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                if (setupMode) "Administrator-Passwort einrichten" else "Administrator-Anmeldung"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (setupMode) {
                    Text(
                        text = "Dieses Passwort schützt Fahrerverwaltung, Pfandkatalog und Server-URL lokal auf dem Gerät (mind. 8 Zeichen).",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text(
                        text = "Demo-Admin-PIN: 0000",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    enabled = !busy,
                    label = { Text("Admin-Passwort / PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_password_input")
                )
                if (setupMode) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = {
                            confirm = it
                            error = null
                        },
                        enabled = !busy,
                        label = { Text("Passwort wiederholen") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_password_confirm")
                    )
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    if (setupMode && password.length < PasswordService.MINIMUM_ADMIN_LENGTH) {
                        error = "Das Passwort muss mindestens 8 Zeichen haben."
                        return@Button
                    }
                    if (setupMode && password != confirm) {
                        error = "Die Passwörter stimmen nicht überein."
                        return@Button
                    }
                    busy = true
                    error = null
                    scope.launch {
                        runCatching {
                            if (setupMode) {
                                onCreateAdmin(password)
                                true
                            } else {
                                onVerifyAdmin(password)
                            }
                        }.onSuccess { ok ->
                            busy = false
                            if (ok) {
                                onAuthorized()
                            } else {
                                error = "Das Passwort ist falsch."
                            }
                        }.onFailure { err ->
                            busy = false
                            error = err.message ?: "Anmeldung fehlgeschlagen."
                        }
                    }
                },
                modifier = Modifier.testTag("admin_auth_submit")
            ) {
                Text(if (busy) "Bitte warten…" else "Weiter")
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
}

/**
 * Vereinheitlichte Fahrer-Verwaltung (ersetzt die doppelten Screens fahrer_profil & fahrer_verwaltung).
 */
@Composable
fun FahrerVerwaltungScreen(
    fahrerListe: List<FahrerData>,
    onBack: () -> Unit,
    onAddFahrer: (String, String, String, String) -> Unit,
    onUpdateFahrer: (Long, String, String, String, String?) -> Unit,
    onDeleteFahrer: (Long) -> Unit
) {
    BackHandler(onBack = onBack)

    val palette = LocalLogisticsPalette.current
    var showAddDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<FahrerData?>(null) }
    var deleteTarget by remember { mutableStateOf<FahrerData?>(null) }

    if (showAddDialog) {
        FahrerFormDialog(
            existing = null,
            onDismiss = { showAddDialog = false },
            onSave = { nr, name, tel, pin ->
                onAddFahrer(nr, name, tel, pin)
                showAddDialog = false
            }
        )
    }

    editTarget?.let { target ->
        FahrerFormDialog(
            existing = target,
            onDismiss = { editTarget = null },
            onSave = { nr, name, tel, pin ->
                onUpdateFahrer(target.id, nr, name, tel, pin.ifBlank { null })
                editTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Fahrer löschen?") },
            text = {
                Text("Fahrer \"${target.name}\" (${target.nummer}) und zugehörige lokale Touren werden gelöscht.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFahrer(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Abbrechen") }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (fahrerListe.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Rounded.PersonOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("Keine Fahrer angelegt", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Tippe auf +, um Fahrer mit Mitarbeiternummer und 4-stelliger PIN anzulegen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(fahrerListe, key = { it.id }) { fahrer ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                if (palette.isHighContrast) 2.dp else 1.dp,
                                palette.glassBorder,
                                RoundedCornerShape(16.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${fahrer.name} (#${fahrer.nummer})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (fahrer.telefon.isBlank()) "Keine Telefonnummer" else "Tel: ${fahrer.telefon}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { editTarget = fahrer },
                                modifier = Modifier.testTag("edit_fahrer_${fahrer.nummer}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Fahrer bearbeiten")
                            }
                            IconButton(
                                onClick = { deleteTarget = fahrer },
                                modifier = Modifier.testTag("delete_fahrer_${fahrer.nummer}")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Fahrer löschen",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp)
                .testTag("add_fahrer_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Neuer Fahrer")
        }
    }
}

@Composable
private fun FahrerFormDialog(
    existing: FahrerData?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var nummer by remember { mutableStateOf(existing?.nummer ?: "") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var telefon by remember { mutableStateOf(existing?.telefon ?: "") }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Neuer Fahrer" else "Fahrer bearbeiten") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nummer,
                    onValueChange = { nummer = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Fahrernummer (z. B. 4700)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = telefon,
                    onValueChange = { telefon = it },
                    label = { Text("Telefonnummer") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text(if (existing == null) "PIN (4 Ziffern)" else "Neue PIN (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("PIN wiederholen") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (nummer.isBlank()) {
                    error = "Fahrernummer erforderlich."
                    return@Button
                }
                if (name.isBlank()) {
                    error = "Name erforderlich."
                    return@Button
                }
                val needsPin = existing == null || pin.isNotEmpty() || confirmPin.isNotEmpty()
                if (needsPin) {
                    if (pin.length != 4) {
                        error = "PIN muss genau 4 Ziffern haben."
                        return@Button
                    }
                    if (pin != confirmPin) {
                        error = "Die PINs stimmen nicht überein."
                        return@Button
                    }
                }
                onSave(nummer.trim(), name.trim(), telefon.trim(), pin)
            }) {
                Text(if (existing == null) "Anlegen" else "Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@Composable
fun PfandAdminScreen(
    pfandKatalog: List<PfandArtikel>,
    serverUrl: String,
    cloudConfig: CloudConfig,
    cloudImportFiles: List<CloudFileItem>,
    isBusy: Boolean,
    cloudFilesError: String?,
    onBack: () -> Unit,
    onSavePfand: (PfandArtikel, Boolean) -> Unit,
    onDeletePfand: (String) -> Unit,
    onImportPfandJson: (String) -> Unit,
    onRefreshCloudImportFiles: () -> Unit,
    onImportPfandFromCloudFile: (CloudFileItem) -> Unit,
    onSaveServerUrl: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val palette = LocalLogisticsPalette.current
    var urlInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var editTarget by remember { mutableStateOf<PfandArtikel?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showCloudPickerDialog by remember { mutableStateOf(false) }
    var pendingCloudPfandFile by remember { mutableStateOf<CloudFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<PfandArtikel?>(null) }
    var pendingImportContent by remember { mutableStateOf<String?>(null) }

    val pfandImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (content != null) {
                showImportDialog = false
                pendingImportContent = content
            }
        }
    }

    if (showCloudPickerDialog) {
        CloudFilePickerDialog(
            title = "Pfandkatalog aus Cloud abholen",
            subtitle = "Wähle eine Softdrink2000-Pfanddatei (softdrink2000_pfand_v1) aus dem Cloud-Import-Ordner:",
            files = cloudImportFiles,
            isBusy = isBusy,
            errorMessage = cloudFilesError,
            onRefresh = onRefreshCloudImportFiles,
            onSelectFile = { file ->
                showCloudPickerDialog = false
                pendingCloudPfandFile = file
            },
            onDismiss = { showCloudPickerDialog = false }
        )
    }

    pendingCloudPfandFile?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingCloudPfandFile = null },
            title = { Text("Pfandkatalog aus Cloud ersetzen?") },
            text = {
                Text(
                    "Die Datei „${file.name}“ wird aus der Cloud geladen und ersetzt den lokalen Pfandkatalog. " +
                        "Bereits erfasste Rückgaben in laufenden Touren bleiben erhalten."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onImportPfandFromCloudFile(file)
                    pendingCloudPfandFile = null
                }) {
                    Text("Katalog ersetzen")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCloudPfandFile = null }) { Text("Abbrechen") }
            }
        )
    }

    if (showImportDialog) {
        PfandImportDialog(
            canImportFromCloud = cloudConfig.canImport,
            cloudLabel = cloudConfig.shortStatusLabel,
            onDismiss = { showImportDialog = false },
            onPickFile = {
                pfandImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onPickFromCloud = {
                showImportDialog = false
                onRefreshCloudImportFiles()
                showCloudPickerDialog = true
            },
            onImportJsonText = { jsonText ->
                showImportDialog = false
                pendingImportContent = jsonText
            }
        )
    }

    if (showCreateDialog) {
        PfandEditDialog(
            artikel = null,
            onDismiss = { showCreateDialog = false },
            onSave = {
                onSavePfand(it, true)
                showCreateDialog = false
            }
        )
    }

    editTarget?.let { target ->
        PfandEditDialog(
            artikel = target,
            onDismiss = { editTarget = null },
            onSave = {
                onSavePfand(it, false)
                editTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Pfandartikel löschen?") },
            text = { Text("${target.nummer} – ${target.bezeichnung}") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePfand(target.nummer)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Abbrechen") }
            }
        )
    }

    pendingImportContent?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingImportContent = null },
            title = { Text("Pfandkatalog ersetzen?") },
            text = {
                Text(
                    "Der ausgewählte Softdrink2000-Pfandkatalog ersetzt den gesamten lokalen Pfandkatalog. " +
                        "Bereits erfasste Rückgaben in laufenden Touren bleiben erhalten."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onImportPfandJson(json)
                    pendingImportContent = null
                }) {
                    Text("Katalog ersetzen")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportContent = null }) { Text("Abbrechen") }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // ERP Server-URL Konfiguration (ersetzt hardcodierte Platzhalter-URL)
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
                            text = "Warenwirtschaft / Server-URL (optional)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("Basis-URL (z. B. https://erp.firma.de)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_server_url_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onSaveServerUrl(urlInput) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("admin_save_url_button")
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("URL speichern")
                            }
                            OutlinedButton(
                                onClick = { showImportDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("admin_import_pfand_button")
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("SD2000-Import")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Lokaler Pfandkatalog (${pfandKatalog.size} Artikel)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            items(pfandKatalog, key = { it.nummer }) { artikel ->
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
                        .clickable { editTarget = artikel }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artikel.bezeichnung,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Nr.: ${artikel.nummer} · ${formatEuro(artikel.pfand)}",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { deleteTarget = artikel }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "${artikel.nummer} löschen",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp)
                .testTag("add_pfand_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Pfandartikel hinzufügen")
        }
    }
}

private const val SAMPLE_PFAND_JSON = """{
  "format": "softdrink2000_pfand_v1",
  "artikel": [
    {
      "nummer": "9020",
      "bezeichnung": "Kasten Bier 20x0,5l",
      "preis": 3.10
    },
    {
      "nummer": "9412",
      "bezeichnung": "Kasten Wasser 12x0,7l",
      "preis": 3.30
    },
    {
      "nummer": "9700",
      "bezeichnung": "Fass mit Pfand 30,00",
      "preis": 30.00
    }
  ]
}"""

@Composable
private fun PfandImportDialog(
    canImportFromCloud: Boolean,
    cloudLabel: String,
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onPickFromCloud: () -> Unit,
    onImportJsonText: (String) -> Unit
) {
    var jsonInput by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Softdrink2000-Pfandkatalog importieren") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Erwartetes JSON-Format (softdrink2000_pfand_v1, Preise mit Dezimalpunkt):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (canImportFromCloud) {
                    OutlinedButton(
                        onClick = onPickFromCloud,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pfand_import_cloud_button")
                    ) {
                        Icon(
                            Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Direkt aus Cloud abholen ($cloudLabel)")
                    }
                }
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = {
                        jsonInput = it
                        error = null
                    },
                    label = { Text("JSON hier einfügen oder Beispiel laden") },
                    placeholder = { Text(SAMPLE_PFAND_JSON, fontFamily = MonoFontFamily) },
                    minLines = 6,
                    maxLines = 10,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pfand_import_json_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            jsonInput = SAMPLE_PFAND_JSON
                            error = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pfand_import_sample_button")
                    ) {
                        Text("Beispiel laden", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPickFile,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pfand_import_pick_file_button")
                    ) {
                        Text("Datei wählen", maxLines = 1)
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (jsonInput.isBlank()) {
                        error = "Bitte zuerst JSON einfügen, Beispiel laden oder eine Datei wählen."
                    } else {
                        onImportJsonText(jsonInput)
                    }
                },
                modifier = Modifier.testTag("pfand_import_confirm_button")
            ) {
                Text("JSON übernehmen")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("pfand_import_back_button")
            ) {
                Text("Zurück")
            }
        }
    )
}

@Composable
private fun PfandEditDialog(
    artikel: PfandArtikel?,
    onDismiss: () -> Unit,
    onSave: (PfandArtikel) -> Unit
) {
    var nummer by remember { mutableStateOf(artikel?.nummer ?: "") }
    var name by remember { mutableStateOf(artikel?.bezeichnung ?: "") }
    var preis by remember {
        mutableStateOf(
            artikel?.pfand?.let { String.format(java.util.Locale.GERMANY, "%.2f", it) } ?: ""
        )
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (artikel == null) "Pfandartikel hinzufügen" else "Pfandartikel bearbeiten") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nummer,
                    onValueChange = { nummer = it },
                    enabled = artikel == null,
                    label = { Text("Pfandnummer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Bezeichnung") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = preis,
                    onValueChange = { preis = it },
                    label = { Text("Pfandwert in Euro (z. B. 3,10)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cleanPreis = preis.trim().replace(',', '.')
                if (nummer.trim().isEmpty()) {
                    error = "Bitte Pfandnummer eingeben."
                    return@Button
                }
                if (name.trim().isEmpty()) {
                    error = "Bitte Bezeichnung eingeben."
                    return@Button
                }
                if (!Regex("""^\d{1,7}(\.\d{1,2})?$""").matches(cleanPreis)) {
                    error = "Bitte einen gültigen Pfandwert eingeben."
                    return@Button
                }
                onSave(PfandArtikel(nummer.trim(), name.trim(), cleanPreis.toDouble()))
            }) {
                Text("Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}
