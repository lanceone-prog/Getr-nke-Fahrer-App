package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TealPfand
import com.example.ui.viewmodel.AppUiState

@Composable
fun SupervisorHubScreen(
    uiState: AppUiState,
    onOpenFahrerVerwaltung: () -> Unit,
    onOpenPfandAndServer: () -> Unit,
    onOpenCloudSettings: () -> Unit,
    onUpdateSupervisorPin: (String) -> Unit,
    onClearSavedTour: () -> Unit,
    onExitSupervisor: () -> Unit
) {
    BackHandler(onBack = onExitSupervisor)

    val palette = LocalLogisticsPalette.current
    var showPinDialog by remember { mutableStateOf(false) }
    var showResetTourDialog by remember { mutableStateOf(false) }

    if (showPinDialog) {
        SupervisorPinChangeDialog(
            onDismiss = { showPinDialog = false },
            onSave = { newSecret ->
                onUpdateSupervisorPin(newSecret)
                showPinDialog = false
            }
        )
    }

    if (showResetTourDialog) {
        AlertDialog(
            onDismissRequest = { showResetTourDialog = false },
            title = { Text("Lokale Tour zurücksetzen?") },
            text = {
                Text(
                    "Die auf diesem Gerät gespeicherte Tour von Fahrer #${uiState.gespeicherteTourDriver} " +
                        "wird unwiderruflich gelöscht."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearSavedTour()
                        showResetTourDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Tour löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetTourDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        // Supervisor Status-Banner
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (palette.isHighContrast) 2.dp else 1.dp,
                        color = palette.amberAccent.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.amberAccent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = palette.amberAccent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Supervisor-Zentrale (#000)",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Vollzugriff auf Fahrer, Pfandkatalog & Geräteeinstellungen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SupervisorMetric("FAHRER", "${uiState.fahrerListe.size}", CobaltPrimary)
                        SupervisorMetric("PFAND", "${uiState.pfandKatalog.size}", TealPfand)
                        SupervisorMetric(
                            "CLOUD",
                            uiState.cloudConfig.shortStatusLabel,
                            if (uiState.cloudConfig.isConfigured) palette.doneTint else palette.cashTint
                        )
                    }
                }
            }
        }

        // Haupt-Verwaltungsmodule
        item {
            SupervisorActionCard(
                title = "Cloud-Dienste (Import & Export)",
                subtitle = if (uiState.cloudConfig.isConfigured) {
                    "Aktiv (${uiState.cloudConfig.mode.label}) · Touren, Pfand & Tagesabschluss direkt abholen/ablegen"
                } else {
                    "Nextcloud, HiDrive, MagentaCLOUD, Google Drive oder OneDrive für Datei-Austausch einrichten"
                },
                icon = Icons.Rounded.CloudSync,
                accent = palette.doneTint,
                testTag = "supervisor_open_cloud",
                onClick = onOpenCloudSettings
            )
        }

        item {
            SupervisorActionCard(
                title = "Fahrer-Verwaltung",
                subtitle = "Fahrer anlegen, bearbeiten, PIN zurücksetzen oder löschen (${uiState.fahrerListe.size} aktiv)",
                icon = Icons.Rounded.ManageAccounts,
                accent = CobaltPrimary,
                testTag = "supervisor_open_fahrer",
                onClick = onOpenFahrerVerwaltung
            )
        }

        item {
            SupervisorActionCard(
                title = "Pfandkatalog & ERP-Server",
                subtitle = "Pfandartikel pflegen, Softdrink2000-Katalog importieren & Server-URL konfigurieren",
                icon = Icons.Rounded.Recycling,
                accent = TealPfand,
                testTag = "supervisor_open_pfand",
                onClick = onOpenPfandAndServer
            )
        }

        item {
            SupervisorActionCard(
                title = "Supervisor-PIN ändern",
                subtitle = "Zugangscode für Nummer 000 und Admin-Bereiche anpassen",
                icon = Icons.Rounded.Key,
                accent = AmberGold,
                testTag = "supervisor_change_pin",
                onClick = { showPinDialog = true }
            )
        }

        item {
            val savedDriver = uiState.gespeicherteTourDriver
            SupervisorActionCard(
                title = "Lokale Offline-Tour verwalten",
                subtitle = if (savedDriver != null) {
                    "Aktive Tour für Fahrer #$savedDriver gespeichert – hier bei Bedarf zurücksetzen"
                } else {
                    "Aktuell ist keine offene Tour auf dem Gerät gespeichert"
                },
                icon = Icons.Rounded.DeleteSweep,
                accent = if (savedDriver != null) CrimsonAlert else Color(0xFF64748B),
                testTag = "supervisor_reset_tour",
                enabled = savedDriver != null,
                onClick = { showResetTourDialog = true }
            )
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = onExitSupervisor,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("supervisor_logout_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Supervisor abmelden (zurück zum Login)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SupervisorMetric(label: String, value: String, color: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun SupervisorActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val palette = LocalLogisticsPalette.current
    val shape = RoundedCornerShape(18.dp)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (palette.isHighContrast) 2.dp else 1.dp,
                color = palette.glassBorder,
                shape = shape
            )
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = if (enabled) 0.16f else 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SupervisorPinChangeDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Supervisor-PIN ändern")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Neue 4-stellige PIN für Supervisor-Login (Nr. 000) festlegen:",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = {
                        newPin = it.filter { ch -> ch.isDigit() }.take(4)
                        error = null
                    },
                    label = { Text("Neue PIN (4 Ziffern)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        confirmPin = it.filter { ch -> ch.isDigit() }.take(4)
                        error = null
                    },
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
                if (newPin.length != 4) {
                    error = "Die Supervisor-PIN muss genau 4 Ziffern haben."
                    return@Button
                }
                if (newPin != confirmPin) {
                    error = "Die PINs stimmen nicht überein."
                    return@Button
                }
                onSave(newPin)
            }) {
                Text("Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}
