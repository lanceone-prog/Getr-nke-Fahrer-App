package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CloudFileItem
import com.example.ui.theme.AmberDarkInk
import com.example.ui.theme.AmberGold
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.viewmodel.AppUiState

@Composable
fun LoginScreen(
    uiState: AppUiState,
    onLogin: (String, String) -> Unit,
    onImportJson: (String, String, String) -> Unit,
    onRefreshCloudImportFiles: () -> Unit,
    onImportTourFromCloudFile: (String, String, CloudFileItem) -> Unit,
    onStartDemo: () -> Unit,
    onConfirmOtherDriver: () -> Unit,
    onDismissOtherDriver: () -> Unit,
    onOpenFahrerVerwaltung: () -> Unit,
    onOpenPfandAdmin: () -> Unit,
    onOpenCloudSettings: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalLogisticsPalette.current
    var fahrerNr by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    var showCloudTourPicker by rememberSaveable { mutableStateOf(false) }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (content != null) {
                localError = null
                onImportJson(fahrerNr, pin, content)
            } else {
                localError = "Die ausgewählte JSON-Datei konnte nicht gelesen werden."
            }
        }
    }

    if (showCloudTourPicker) {
        CloudFilePickerDialog(
            title = "Tour aus Cloud abholen",
            subtitle = "Wähle eine Tour-JSON aus dem Cloud-Import-Ordner für Fahrer #${fahrerNr.trim()}:",
            files = uiState.cloudImportFiles,
            isBusy = uiState.isBusy,
            errorMessage = uiState.cloudFilesError,
            onRefresh = onRefreshCloudImportFiles,
            onSelectFile = { file ->
                showCloudTourPicker = false
                onImportTourFromCloudFile(fahrerNr, pin, file)
            },
            onDismiss = { showCloudTourPicker = false }
        )
    }

    // Sauberer Dialog bei Tourwechsel (behebt den rohen "other_driver:"-Fehlertext)
    uiState.otherDriverPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = onDismissOtherDriver,
            title = { Text("Tour von anderem Fahrer löschen?") },
            text = {
                Text(
                    "Es existiert noch eine gespeicherte Tour von Fahrer ${prompt.existingDriverNr}.\n\n" +
                        "Diese wird gelöscht, wenn du dich als Fahrer ${prompt.newDriverNr} anmeldest."
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmOtherDriver,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Tour löschen & anmelden")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissOtherDriver) {
                    Text("Abbrechen")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        palette.amberAccent.copy(alpha = if (palette.isDark) 0.18f else 0.12f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Theme-Umschalter oben rechts
        IconButton(
            onClick = onToggleTheme,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .clip(CircleShape)
                .background(palette.glassSurface)
                .border(1.dp, palette.glassBorder, CircleShape)
                .testTag("login_theme_toggle")
        ) {
            Icon(
                imageVector = if (palette.isDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                contentDescription = "Design umschalten",
                tint = palette.amberAccent
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 520.dp),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Hero-Banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_login_hero_1797115065872),
                            contentDescription = "Getränke-Zustellung Lieferfahrzeug",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color(0xD9141118)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(20.dp)
                        ) {
                            Text(
                                text = "Getränke-Zustellung",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Offline-Tour · Softdrink2000 · Leergut & Belegdruck",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (uiState.gespeicherteTourDriver != null) {
                            Surface(
                                color = palette.cashSurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Lokale Tour gespeichert für Fahrer #${uiState.gespeicherteTourDriver}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.cashTint,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = fahrerNr,
                            onValueChange = { value ->
                                fahrerNr = value.filter { it.isDigit() }
                                localError = null
                            },
                            label = { Text("Fahrer- oder Supervisor-Nr.") },
                            placeholder = { Text("000 = Supervisor · 999 = Demo-Fahrer") },
                            leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_driver_number")
                        )

                        OutlinedTextField(
                            value = pin,
                            onValueChange = { value ->
                                pin = value.filter { it.isDigit() }.take(4)
                                localError = null
                            },
                            label = { Text("PIN (4 Ziffern)") },
                            placeholder = { Text("Demo: 0000") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { onLogin(fahrerNr, pin) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_driver_pin")
                        )

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Supervisor: Nr. 000 · PIN 0000\nDemo-Fahrer: Nr. 999 · PIN 0000",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        val errorToDisplay = localError ?: uiState.loginError
                        if (!errorToDisplay.isNullOrBlank()) {
                            Surface(
                                color = palette.alertSurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorToDisplay,
                                    color = palette.alertTint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = { onLogin(fahrerNr, pin) },
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberGold,
                                contentColor = AmberDarkInk
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("login_submit_button")
                        ) {
                            if (uiState.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = AmberDarkInk
                                )
                            } else {
                                Icon(Icons.Rounded.Login, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (fahrerNr.trim() == "000") {
                                        "Supervisor-Bereich öffnen"
                                    } else {
                                        "Anmelden & Tour starten"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = onStartDemo,
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("login_demo_tour_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Demo-Tour (Fahrer 999) direkt testen")
                        }

                        if (uiState.cloudConfig.canImport) {
                            OutlinedButton(
                                onClick = {
                                    if (fahrerNr.isBlank() || pin.length != 4) {
                                        localError = "Bitte zuerst Fahrernummer und 4-stellige PIN eingeben."
                                    } else {
                                        localError = null
                                        onRefreshCloudImportFiles()
                                        showCloudTourPicker = true
                                    }
                                },
                                enabled = !uiState.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("login_import_cloud_button")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Tour aus Cloud abholen (${uiState.cloudConfig.shortStatusLabel})")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                if (fahrerNr.isBlank() || pin.length != 4) {
                                    localError = "Bitte zuerst Fahrernummer und 4-stellige PIN eingeben."
                                } else {
                                    localError = null
                                    jsonImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            },
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("login_import_json_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Offline-Datei importieren (JSON)")
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Text(
                            text = "Einstellungen (${uiState.fahrerListe.size} Fahrer · ${uiState.pfandKatalog.size} Pfand · Cloud: ${uiState.cloudConfig.shortStatusLabel})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenFahrerVerwaltung,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("login_open_fahrer_admin")
                            ) {
                                Icon(
                                    Icons.Rounded.ManageAccounts,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Fahrer", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenPfandAdmin,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("login_open_pfand_admin")
                            ) {
                                Icon(
                                    Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Pfand", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenCloudSettings,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("login_open_cloud_admin")
                            ) {
                                Icon(
                                    Icons.Rounded.CloudSync,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cloud", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
