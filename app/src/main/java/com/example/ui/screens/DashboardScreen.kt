package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AuftragsStatus
import com.example.data.model.Tour
import com.example.data.model.formatEuro
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.EmeraldDone
import com.example.ui.theme.IndigoArchive
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OrangeCash
import com.example.ui.theme.SlateAdmin
import com.example.ui.theme.TealPfand

private data class DashboardTileItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit
)

@Composable
fun DashboardScreen(
    tour: Tour,
    cloudStatusLabel: String,
    onSaveAbfahrtCheck: (Int) -> Unit,
    onOpenTourListe: () -> Unit,
    onOpenLadeliste: () -> Unit,
    onStartMapsRoute: () -> Unit,
    onOpenFertigeAuftraege: () -> Unit,
    onOpenWhatsApp: () -> Unit,
    onOpenTagesabschluss: () -> Unit,
    onOpenPfandAdmin: () -> Unit,
    onOpenFahrerVerwaltung: () -> Unit,
    onOpenCloudSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val palette = LocalLogisticsPalette.current
    val offeneCount = tour.auftraege.count { it.status != AuftragsStatus.ERLEDIGT }
    val erledigteCount = tour.auftraege.count { it.status == AuftragsStatus.ERLEDIGT }

    // Pflicht-Abfahrtskontrolle beim ersten Öffnen einer Tour
    if (!tour.abfahrtCheckOk) {
        AbfahrtsKontrolleDialog(onConfirm = onSaveAbfahrtCheck)
    }

    val tiles = listOf(
        DashboardTileItem(
            id = "tour_liste",
            title = "Tour Liste",
            subtitle = "$offeneCount offene Kunden",
            icon = Icons.Rounded.Route,
            accent = CobaltPrimary,
            onClick = onOpenTourListe
        ),
        DashboardTileItem(
            id = "ladeliste",
            title = "Ladeliste & Bestand",
            subtitle = "LKW-Ladung prüfen / anpassen",
            icon = Icons.Rounded.Inventory2,
            accent = TealPfand,
            onClick = onOpenLadeliste
        ),
        DashboardTileItem(
            id = "google_maps",
            title = "Google Maps",
            subtitle = "Sortierte Route starten",
            icon = Icons.Rounded.Map,
            accent = EmeraldDone,
            onClick = onStartMapsRoute
        ),
        DashboardTileItem(
            id = "fertige_auftraege",
            title = "Fertige Aufträge",
            subtitle = "$erledigteCount erledigt (Nachdruck/PDF)",
            icon = Icons.Rounded.CheckCircle,
            accent = IndigoArchive,
            onClick = onOpenFertigeAuftraege
        ),
        DashboardTileItem(
            id = "whatsapp",
            title = "WhatsApp",
            subtitle = "Dispo / Chat öffnen",
            icon = Icons.Rounded.Chat,
            accent = Color(0xFF16A34A),
            onClick = onOpenWhatsApp
        ),
        DashboardTileItem(
            id = "tagesabschluss",
            title = "Tag abschließen",
            subtitle = if (tour.isSoftdrinkTour) {
                "Kontrollbericht exportieren"
            } else {
                "Kassensturz (${formatEuro(tour.tagesKasseBar)} Bar)"
            },
            icon = Icons.Rounded.PointOfSale,
            accent = OrangeCash,
            onClick = onOpenTagesabschluss
        ),
        DashboardTileItem(
            id = "pfand_admin",
            title = "Pfandverwaltung",
            subtitle = "Administrator & Server",
            icon = Icons.Rounded.AdminPanelSettings,
            accent = SlateAdmin,
            onClick = onOpenPfandAdmin
        ),
        DashboardTileItem(
            id = "fahrer_admin",
            title = "Fahrer-Verwaltung",
            subtitle = "Administrator (Anlegen/Ändern)",
            icon = Icons.Rounded.ManageAccounts,
            accent = Color(0xFF475569),
            onClick = onOpenFahrerVerwaltung
        ),
        DashboardTileItem(
            id = "cloud_settings",
            title = "Cloud-Dienste",
            subtitle = "Import/Export ($cloudStatusLabel)",
            icon = Icons.Rounded.CloudSync,
            accent = Color(0xFF0284C7),
            onClick = onOpenCloudSettings
        ),
        DashboardTileItem(
            id = "logout",
            title = "Fahrer abmelden",
            subtitle = "Tour bleibt lokal gesichert",
            icon = Icons.AutoMirrored.Rounded.Logout,
            accent = Color(0xFF64748B),
            onClick = onLogout
        )
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 700.dp) 3 else 2

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(columns) }) {
                TourKpiBanner(
                    tour = tour,
                    offeneCount = offeneCount,
                    erledigteCount = erledigteCount,
                    highContrast = palette.isHighContrast
                )
            }

            items(tiles, key = { it.id }) { tile ->
                DashboardActionTile(tile = tile)
            }
        }
    }
}

@Composable
private fun TourKpiBanner(
    tour: Tour,
    offeneCount: Int,
    erledigteCount: Int,
    highContrast: Boolean
) {
    val palette = LocalLogisticsPalette.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (highContrast) 2.dp else 1.dp,
                color = if (highContrast) Color.Black else palette.glassBorder,
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            KpiStatBlock(
                label = "OFFEN",
                value = "$offeneCount",
                accent = palette.amberAccent,
                modifier = Modifier.weight(1f)
            )
            KpiStatBlock(
                label = "ERLEDIGT",
                value = "$erledigteCount/${tour.auftraege.size}",
                accent = palette.doneTint,
                modifier = Modifier.weight(1f)
            )
            KpiStatBlock(
                label = if (tour.isSoftdrinkTour) "MODUS" else "BAR-KASSE",
                value = if (tour.isSoftdrinkTour) "SD2000" else formatEuro(tour.tagesKasseBar),
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1.3f)
            )
        }
    }
}

@Composable
private fun KpiStatBlock(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DashboardActionTile(tile: DashboardTileItem) {
    val palette = LocalLogisticsPalette.current
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        tile.accent,
                        tile.accent.copy(alpha = 0.82f)
                    )
                )
            )
            .border(
                width = if (palette.isHighContrast) 2.dp else 1.dp,
                color = if (palette.isHighContrast) Color.Black else Color.White.copy(alpha = 0.16f),
                shape = shape
            )
            .clickable(onClick = tile.onClick)
            .padding(16.dp)
            .testTag("dashboard_tile_${tile.id}")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tile.icon,
                    contentDescription = tile.title,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column {
                Text(
                    text = tile.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tile.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AbfahrtsKontrolleDialog(onConfirm: (Int) -> Unit) {
    var kmText by rememberSaveable { mutableStateOf("") }
    var ladungOk by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Abfahrtskontrolle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Bitte Kilometerstand erfassen und Fahrzeug- sowie Ladungssicherung vor Abfahrt bestätigen.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = kmText,
                    onValueChange = { kmText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Aktueller Kilometerstand") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("abfahrt_km_input")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { ladungOk = !ladungOk }
                        .padding(vertical = 6.dp)
                        .testTag("abfahrt_checkbox")
                ) {
                    Checkbox(checked = ladungOk, onCheckedChange = { ladungOk = it })
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Fahrzeug & Ladungssicherung geprüft",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(kmText.toIntOrNull() ?: 0) },
                enabled = ladungOk,
                modifier = Modifier.testTag("abfahrt_confirm_button")
            ) {
                Text("Bestätigen & Tour starten")
            }
        }
    )
}
