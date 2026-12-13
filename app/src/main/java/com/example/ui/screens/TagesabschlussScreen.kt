package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AuftragsStatus
import com.example.data.model.CloudConfig
import com.example.data.model.Tour
import com.example.data.model.formatEuro
import com.example.ui.theme.AmberDarkInk
import com.example.ui.theme.AmberGold
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily

@Composable
fun TagesabschlussScreen(
    tour: Tour,
    cloudConfig: CloudConfig,
    isBusy: Boolean,
    awaitingSoftdrinkConfirm: Boolean,
    onBack: () -> Unit,
    onExportDayClosing: () -> Unit,
    onUploadDayClosingToCloud: () -> Unit,
    onConfirmCloseSoftdrinkTour: () -> Unit,
    onKeepSoftdrinkTourOpen: () -> Unit
) {
    BackHandler(onBack = onBack)

    val palette = LocalLogisticsPalette.current
    val erledigt = tour.auftraege.count { it.status == AuftragsStatus.ERLEDIGT }
    val offen = tour.auftraege.count { it.status != AuftragsStatus.ERLEDIGT }
    val leergutGesamt = tour.auftraege.sumOf { a -> a.leergutRueckgabe.sumOf { it.menge } }

    if (awaitingSoftdrinkConfirm) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Empfang prüfen") },
            text = {
                Text(
                    "Das Teilen bestätigt noch keinen Empfang im Büro. " +
                        "Erst wenn JSON, Kontrollbericht und Belegerstellung im Büro angekommen und geprüft sind, " +
                        "sollte die lokale Tour gelöscht werden."
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmCloseSoftdrinkTour,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Empfang geprüft, Tour löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = onKeepSoftdrinkTourOpen) {
                    Text("Tour behalten")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.cashSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    if (palette.isHighContrast) 2.dp else 1.dp,
                    palette.cashTint.copy(alpha = 0.5f),
                    RoundedCornerShape(22.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (tour.isSoftdrinkTour) {
                        "SOFTDRINK2000 · KEIN KASSENSTURZ"
                    } else {
                        "KASSENSTURZ · ZU ÜBERGEBENDES BARGELD"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.cashTint,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (tour.isSoftdrinkTour) {
                    Text(
                        text = "Kontrollbeträge sind keine Zahlungsaufforderung. Export enthält Rückmeldung, Kontrollbericht und Belegerstellung.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        text = formatEuro(tour.tagesKasseBar),
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.cashTint
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryRow("Tour-ID", tour.tourId)
                SummaryRow("Datum", tour.datum)
                SummaryRow("Start-Kilometer", tour.kilometerStart?.let { "$it km" } ?: "—")
                SummaryRow("Abgeschlossene Stopps", "$erledigt")
                SummaryRow("Offen / Nicht angetroffen", "$offen")
                SummaryRow("Aufgenommenes Leergut", "$leergutGesamt Stk.")
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        if (cloudConfig.canExport) {
            FilledTonalButton(
                onClick = onUploadDayClosingToCloud,
                enabled = !isBusy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("tagesabschluss_cloud_upload_button")
            ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Direkt in Cloud exportieren (${cloudConfig.shortStatusLabel})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Button(
            onClick = onExportDayClosing,
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(
                containerColor = AmberGold,
                contentColor = AmberDarkInk
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .testTag("tagesabschluss_export_button")
        ) {
            if (isBusy) {
                CircularProgressIndicator(color = AmberDarkInk)
            } else {
                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (tour.isSoftdrinkTour) {
                        "Kontrollbericht & Belegerstellung teilen"
                    } else {
                        "Tag abschließen & Daten exportieren"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}
