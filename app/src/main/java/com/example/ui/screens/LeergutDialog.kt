package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Auftrag
import com.example.data.model.BelegTyp
import com.example.data.model.LeergutPosition
import com.example.data.model.PfandArtikel
import com.example.data.model.formatEuro
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TealPfand

@Composable
fun LeergutDialog(
    auftrag: Auftrag,
    katalog: List<PfandArtikel>,
    onDismiss: () -> Unit,
    onSave: (List<LeergutPosition>) -> Unit
) {
    val palette = LocalLogisticsPalette.current
    val isRechnung = auftrag.belegTyp == BelegTyp.RECHNUNG
    val maxMenge = if (auftrag.isSoftdrink) 100_000 else Int.MAX_VALUE

    val artikelListe = remember(auftrag, katalog) {
        val existingMap = auftrag.leergutRueckgabe.associateBy { it.gebindeId }
        val fromKatalog = katalog.map { art ->
            existingMap[art.nummer]?.let {
                PfandArtikel(art.nummer, it.bezeichnung, it.pfandEinzel)
            } ?: art
        }
        val extra = auftrag.leergutRueckgabe
            .filter { pos -> katalog.none { it.nummer == pos.gebindeId } }
            .map { PfandArtikel(it.gebindeId, it.bezeichnung, it.pfandEinzel) }
        fromKatalog + extra
    }

    val mengen = remember(auftrag) {
        mutableStateMapOf<String, Int>().apply {
            auftrag.leergutRueckgabe.forEach { put(it.gebindeId, it.menge) }
        }
    }

    var filter by remember { mutableStateOf("") }
    var directInputTarget by remember { mutableStateOf<PfandArtikel?>(null) }

    val gefiltert = remember(artikelListe, filter) {
        val q = filter.trim().lowercase()
        if (q.isEmpty()) artikelListe
        else artikelListe.filter {
            it.nummer.lowercase().contains(q) || it.bezeichnung.lowercase().contains(q)
        }
    }

    val kontrollzahl = mengen.values.sum()
    val rueckpfand = artikelListe.sumOf { (mengen[it.nummer] ?: 0) * it.pfand }

    directInputTarget?.let { target ->
        MengeEingabeDialog(
            artikel = target,
            initialMenge = mengen[target.nummer] ?: 0,
            maxMenge = if (auftrag.isSoftdrink) 100_000 else null,
            onDismiss = { directInputTarget = null },
            onConfirm = { value ->
                mengen[target.nummer] = value
                directInputTarget = null
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Recycling, contentDescription = null, tint = palette.pfandTint)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Leergut / Rückpfand erfassen",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Schließen")
                    }
                }

                // Filterfeld
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    label = { Text("Pfandartikel filtern (Bezeichnung oder Nr.)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("leergut_search_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Artikelliste
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (gefiltert.isEmpty()) {
                        item {
                            Text(
                                text = "Keine passenden Pfandartikel gefunden.",
                                modifier = Modifier.padding(24.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(gefiltert, key = { it.nummer }) { artikel ->
                            val menge = mengen[artikel.nummer] ?: 0
                            val rowBg = if (menge > 0) {
                                palette.pfandTint.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
                            } else {
                                Color.Transparent
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artikel.bezeichnung,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = buildString {
                                            append("Nr.: ${artikel.nummer}")
                                            if (isRechnung) append(" · Pfand: ${formatEuro(artikel.pfand)}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val next = (menge - 1).coerceAtLeast(0)
                                        mengen[artikel.nummer] = next
                                    },
                                    enabled = menge > 0
                                ) {
                                    Icon(
                                        Icons.Rounded.RemoveCircleOutline,
                                        contentDescription = "${artikel.nummer} verringern",
                                        tint = if (menge > 0) palette.alertTint else MaterialTheme.colorScheme.outline
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .width(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (menge > 0) TealPfand else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .border(
                                            1.dp,
                                            if (menge > 0) TealPfand else palette.glassBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { directInputTarget = artikel }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$menge",
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = if (menge > 0) Color.White else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val next = (menge + 1).coerceAtMost(maxMenge)
                                        mengen[artikel.nummer] = next
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.AddCircleOutline,
                                        contentDescription = "${artikel.nummer} erhöhen",
                                        tint = palette.doneTint
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }

                // Footer mit Kontrollzahl & Übernehmen
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kontrollzahl: $kontrollzahl Stk.",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = MonoFontFamily
                            )
                            if (isRechnung) {
                                Text(
                                    text = "${if (auftrag.isSoftdrink) "Katalogwert v. St." else "Rückpfand"}: ${formatEuro(rueckpfand)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.pfandTint
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val result = artikelListe.mapNotNull { art ->
                                    val qty = mengen[art.nummer] ?: 0
                                    if (qty > 0) {
                                        LeergutPosition(
                                            gebindeId = art.nummer,
                                            bezeichnung = art.bezeichnung,
                                            menge = qty,
                                            pfandEinzel = art.pfand
                                        )
                                    } else {
                                        null
                                    }
                                }
                                onSave(result)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TealPfand,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("leergut_save_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Übernehmen")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MengeEingabeDialog(
    artikel: PfandArtikel,
    initialMenge: Int,
    maxMenge: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var text by remember { mutableStateOf(initialMenge.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Menge: ${artikel.bezeichnung}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it.filter { ch -> ch.isDigit() }
                        error = null
                    },
                    label = { Text("Anzahl") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (delta in listOf(5, 10, 20)) {
                        TextButton(onClick = {
                            val current = text.toIntOrNull() ?: 0
                            text = (current + delta).toString()
                        }) {
                            Text("+$delta")
                        }
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = text.toIntOrNull()
                if (parsed == null || (maxMenge != null && parsed > maxMenge)) {
                    error = if (maxMenge == null) {
                        "Bitte eine gültige Anzahl eingeben."
                    } else {
                        "Bitte eine Anzahl bis $maxMenge eingeben."
                    }
                } else {
                    onConfirm(parsed)
                }
            }) {
                Text("Übernehmen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}
