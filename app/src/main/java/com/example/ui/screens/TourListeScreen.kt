package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Auftrag
import com.example.data.model.AuftragsStatus
import com.example.data.model.BelegTyp
import com.example.data.model.Tour
import com.example.data.model.ZahlungsArt
import com.example.data.model.formatEuro
import com.example.ui.components.StatusChipBadge
import com.example.ui.theme.EmeraldDone
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily

@Composable
fun TourListeScreen(
    tour: Tour,
    onMoveAuftrag: (Int, Int) -> Unit,
    onOpenAuftrag: (String) -> Unit,
    onStartMapsRoute: () -> Unit
) {
    val palette = LocalLogisticsPalette.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Maps-Routen-Leiste oben
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${tour.auftraege.size} Stopps · Reihenfolge anpassen",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onStartMapsRoute,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldDone,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("tour_maps_route_button")
            ) {
                Icon(
                    Icons.Rounded.Navigation,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Google Maps")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(tour.auftraege, key = { _, a -> a.auftragId }) { index, auftrag ->
                val cardBg = when {
                    auftrag.status == AuftragsStatus.ERLEDIGT -> palette.doneSurface
                    auftrag.status == AuftragsStatus.NICHT_ANGETROFFEN -> palette.alertSurface
                    auftrag.belegTyp == BelegTyp.RECHNUNG && auftrag.zahlungsArtSoll == ZahlungsArt.BAR ->
                        palette.cashSurface
                    else -> MaterialTheme.colorScheme.surface
                }
                val borderColor = when {
                    palette.isHighContrast -> Color.Black
                    auftrag.status == AuftragsStatus.ERLEDIGT -> palette.doneTint.copy(alpha = 0.4f)
                    auftrag.status == AuftragsStatus.NICHT_ANGETROFFEN -> palette.alertTint.copy(alpha = 0.4f)
                    auftrag.belegTyp == BelegTyp.RECHNUNG && auftrag.zahlungsArtSoll == ZahlungsArt.BAR ->
                        palette.cashTint.copy(alpha = 0.45f)
                    else -> palette.glassBorder
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(if (palette.isHighContrast) 2.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenAuftrag(auftrag.auftragId) }
                        .testTag("tour_stop_${auftrag.auftragId}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = auftrag.kunde.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                AuftragStatusBadge(auftrag = auftrag)
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = auftrag.kunde.vollstaendigeAdresse,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${auftrag.auftragId} · ${auftrag.positionen.size} Pos.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (auftrag.kunde.bemerkung.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Hinweis: ${auftrag.kunde.bemerkung}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.alertTint
                                )
                            }
                        }

                        // Auf/Ab Sortier-Steuerung (große 48dp Touch-Ziele für Handschuhe/Tablet)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { onMoveAuftrag(index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier.testTag("move_up_${auftrag.auftragId}")
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Nach oben verschieben"
                                )
                            }
                            IconButton(
                                onClick = { onMoveAuftrag(index, index + 1) },
                                enabled = index < tour.auftraege.lastIndex,
                                modifier = Modifier.testTag("move_down_${auftrag.auftragId}")
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Nach unten verschieben"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuftragStatusBadge(auftrag: Auftrag) {
    val palette = LocalLogisticsPalette.current
    when {
        auftrag.status == AuftragsStatus.ERLEDIGT ->
            StatusChipBadge("Erledigt", EmeraldDone, Color.White)
        auftrag.status == AuftragsStatus.NICHT_ANGETROFFEN ->
            StatusChipBadge("Nicht da", palette.alertTint, Color.White)
        auftrag.belegTyp == BelegTyp.LIEFERSCHEIN ->
            StatusChipBadge("Lieferschein", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        auftrag.isSoftdrink ->
            StatusChipBadge("Abgleich", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        auftrag.zahlungsArtSoll == ZahlungsArt.BAR ->
            StatusChipBadge("BAR ${formatEuro(auftrag.endSummeBrutto)}", palette.amberAccent, palette.onAmberAccent)
        else ->
            StatusChipBadge(formatEuro(auftrag.endSummeBrutto), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface)
    }
}
