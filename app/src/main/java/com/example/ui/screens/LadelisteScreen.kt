package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AuftragsStatus
import com.example.data.model.Tour
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily

private data class LadeArtikelSummary(
    val artNr: String,
    val bezeichnung: String,
    val sollGesamt: Int,
    val istGeladenGesamt: Int,
    val bereitsAusgeliefert: Int,
    val bruchMenge: Int
) {
    val nochAnBord: Int
        get() = (istGeladenGesamt - bereitsAusgeliefert - bruchMenge).coerceAtLeast(0)
}

@Composable
fun LadelisteScreen(
    tour: Tour,
    onAdjustMenge: (String, Int) -> Unit
) {
    val palette = LocalLogisticsPalette.current

    val artikelListe = remember(tour) {
        val map = linkedMapOf<String, LadeArtikelSummary>()
        for (auftrag in tour.auftraege) {
            for (pos in auftrag.positionen) {
                val prev = map[pos.artNr] ?: LadeArtikelSummary(
                    artNr = pos.artNr,
                    bezeichnung = pos.bezeichnung,
                    sollGesamt = 0,
                    istGeladenGesamt = 0,
                    bereitsAusgeliefert = 0,
                    bruchMenge = 0
                )
                map[pos.artNr] = prev.copy(
                    sollGesamt = prev.sollGesamt + pos.mengeSoll,
                    istGeladenGesamt = prev.istGeladenGesamt + pos.mengeIst,
                    bereitsAusgeliefert = prev.bereitsAusgeliefert +
                        if (auftrag.status == AuftragsStatus.ERLEDIGT) pos.mengeIst else 0
                )
            }
            for (bruch in auftrag.bruchUndZugaben) {
                val prev = map[bruch.artNr] ?: continue
                map[bruch.artNr] = prev.copy(bruchMenge = prev.bruchMenge + bruch.menge)
            }
        }
        map.values.toList()
    }

    val leergutAnBord = remember(tour) {
        val map = linkedMapOf<String, Int>()
        for (auftrag in tour.auftraege) {
            for (lg in auftrag.leergutRueckgabe) {
                map[lg.bezeichnung] = (map[lg.bezeichnung] ?: 0) + lg.menge
            }
        }
        map.entries.toList()
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column {
                Text(
                    text = "Vollgut (Geladen / Noch auf dem LKW)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Falls im Lager Ware fehlt, hier vor Abfahrt die Menge reduzieren:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(artikelListe, key = { it.artNr }) { item ->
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
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.bezeichnung,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Art.-Nr: ${item.artNr} · Bestellt: ${item.sollGesamt} · Ausgeliefert: ${item.bereitsAusgeliefert}" +
                                    if (item.bruchMenge > 0) " · Bruch: ${item.bruchMenge}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "An Bord",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${item.nochAnBord}",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Geladen gesamt:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalIconButton(
                                onClick = { onAdjustMenge(item.artNr, -1) },
                                enabled = item.istGeladenGesamt > 0,
                                modifier = Modifier.testTag("lade_minus_${item.artNr}")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Lademenge reduzieren")
                            }
                            Text(
                                text = "${item.istGeladenGesamt}",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            FilledTonalIconButton(
                                onClick = { onAdjustMenge(item.artNr, +1) },
                                enabled = item.istGeladenGesamt < item.sollGesamt,
                                modifier = Modifier.testTag("lade_plus_${item.artNr}")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Lademenge erhöhen")
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Aufgenommenes Leergut an Bord",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (leergutAnBord.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Noch kein Leergut auf dieser Tour aufgenommen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(leergutAnBord, key = { it.key }) { entry ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.doneSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Recycling, contentDescription = null, tint = palette.doneTint)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = entry.key,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${entry.value} Stk.",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.doneTint
                        )
                    }
                }
            }
        }
    }
}
