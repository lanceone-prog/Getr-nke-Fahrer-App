package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.model.Auftrag
import com.example.data.model.AuftragsPosition
import com.example.data.model.BelegTyp
import com.example.data.model.BruchPosition
import com.example.data.model.LeergutPosition
import com.example.data.model.PfandArtikel
import com.example.data.model.formatEuro
import com.example.ui.theme.EmeraldDone
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TealPfand
import java.io.File

@Composable
fun AuftragDetailScreen(
    auftrag: Auftrag,
    pfandKatalog: List<PfandArtikel>,
    onBack: () -> Unit,
    onCallCustomer: (String) -> Unit,
    onNavigateCustomer: () -> Unit,
    onChangePositionMenge: (Int, Int) -> Unit,
    onUpdateNotiz: (String, Boolean) -> Unit,
    onSaveLeergut: (List<LeergutPosition>) -> Unit,
    onAddBruch: (BruchPosition) -> Unit,
    onMarkNotAtHome: (String?) -> Unit,
    onProceedToAbschluss: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val palette = LocalLogisticsPalette.current
    val isRechnung = auftrag.belegTyp == BelegTyp.RECHNUNG

    var notizText by remember(auftrag.auftragId) { mutableStateOf(auftrag.fahrerNotiz) }
    var dauerhaft by remember(auftrag.auftragId) { mutableStateOf(auftrag.notizDauerhaftMerken) }
    var showLeergutDialog by remember { mutableStateOf(false) }
    var showBruchDialog by remember { mutableStateOf(false) }
    var showNoLeergutWarning by remember { mutableStateOf(false) }
    var pendingPhotoPath by remember { mutableStateOf<String?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = if (success) pendingPhotoPath else null
        onMarkNotAtHome(path)
        onBack()
    }

    fun launchPhotoOrMarkDirectly() {
        val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
        val photoFile = File(photosDir, "nicht_da_${auftrag.auftragId}_${System.currentTimeMillis()}.jpg")
        pendingPhotoPath = photoFile.absolutePath
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        }.getOrNull()
        if (uri != null) {
            runCatching { takePictureLauncher.launch(uri) }
                .onFailure {
                    onMarkNotAtHome(null)
                    onBack()
                }
        } else {
            onMarkNotAtHome(null)
            onBack()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchPhotoOrMarkDirectly()
        } else {
            onMarkNotAtHome(null)
            onBack()
        }
    }

    if (showLeergutDialog) {
        LeergutDialog(
            auftrag = auftrag,
            katalog = pfandKatalog,
            onDismiss = { showLeergutDialog = false },
            onSave = { list ->
                onSaveLeergut(list)
                showLeergutDialog = false
            }
        )
    }

    if (showBruchDialog && auftrag.positionen.isNotEmpty()) {
        BruchDialog(
            positionen = auftrag.positionen,
            onDismiss = { showBruchDialog = false },
            onConfirm = { bruch ->
                onAddBruch(bruch)
                showBruchDialog = false
            }
        )
    }

    if (showNoLeergutWarning) {
        AlertDialog(
            onDismissRequest = { showNoLeergutWarning = false },
            title = { Text("Kein Leergut erfasst") },
            text = {
                Text("Es wurde Ware geliefert, aber 0 Leergut eingetragen. Trotzdem zum Abschluss gehen?")
            },
            confirmButton = {
                Button(onClick = {
                    showNoLeergutWarning = false
                    onProceedToAbschluss()
                }) {
                    Text("Ja, weiter")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNoLeergutWarning = false
                    showLeergutDialog = true
                }) {
                    Text("Zurück & Pfand erfassen")
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Kundenkopf & Bemerkung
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
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = auftrag.kunde.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Kd-Nr: ${auftrag.kunde.kdNr} · ${auftrag.kunde.vollstaendigeAdresse}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (auftrag.kunde.telefon.isNotBlank()) {
                                FilledTonalIconButton(
                                    onClick = { onCallCustomer(auftrag.kunde.telefon) },
                                    modifier = Modifier.testTag("detail_call_button")
                                ) {
                                    Icon(Icons.Rounded.Phone, contentDescription = "Kunde anrufen")
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            FilledTonalIconButton(
                                onClick = onNavigateCustomer,
                                modifier = Modifier.testTag("detail_maps_button")
                            ) {
                                Icon(Icons.Rounded.Directions, contentDescription = "Navigation starten")
                            }
                        }

                        if (auftrag.kunde.bemerkung.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.cashSurface)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = null, tint = palette.cashTint)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = auftrag.kunde.bemerkung,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.cashTint
                                )
                            }
                        }
                    }
                }
            }

            // 2. Artikelpositionen
            itemsIndexed(auftrag.positionen) { index, pos ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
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
                                text = pos.bezeichnung,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    auftrag.isSoftdrink -> "Art.-Nr: ${pos.artNr} · Bestellt: ${pos.mengeSoll}"
                                    isRechnung -> "Bestellt: ${pos.mengeSoll} · ${formatEuro(pos.einzelPreisBrutto)} + ${formatEuro(pos.pfandEinzel)} Pfand"
                                    else -> "Bestellt: ${pos.mengeSoll} · Pfand: ${formatEuro(pos.pfandEinzel)} je Einheit"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { onChangePositionMenge(index, -1) },
                            enabled = pos.mengeIst > 0,
                            modifier = Modifier.testTag("pos_minus_$index")
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Menge verringern")
                        }

                        Text(
                            text = "${pos.mengeIst}",
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        FilledTonalIconButton(
                            onClick = { onChangePositionMenge(index, +1) },
                            enabled = pos.mengeIst < pos.mengeSoll,
                            modifier = Modifier.testTag("pos_plus_$index")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Menge erhöhen")
                        }
                    }
                }
            }

            // 3. Automatische Storno-/Fehlmengen-Positionen
            itemsIndexed(auftrag.stornoMinusPositionen) { _, storno ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.alertSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.RemoveCircle,
                            contentDescription = null,
                            tint = palette.alertTint
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = storno.bezeichnung,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.alertTint
                            )
                            if (isRechnung && !auftrag.isSoftdrink) {
                                Text(
                                    text = "Korrektur inkl. Pfand: ${formatEuro(storno.mengeIst * (storno.einzelPreisBrutto + storno.pfandEinzel))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.alertTint
                                )
                            }
                        }
                        Text(
                            text = "${storno.mengeIst} Stk.",
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = palette.alertTint
                        )
                    }
                }
            }

            // 4. Softdrink2000 bereits gebuchtes Leergut
            val sdVorhanden = auftrag.softdrinkVorhandenesLeergut
            if (auftrag.isSoftdrink && sdVorhanden.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Bereits in Softdrink2000 gebucht:",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            sdVorhanden.forEach { item ->
                                Text(
                                    text = "${item.menge}x ${item.bezeichnung} (${formatEuro(item.betragGesamt)})",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // 5. Neu erfasstes Leergut / Rückpfand
            if (auftrag.leergutRueckgabe.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.doneSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Erfasstes Rückpfand / Leergut:",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.doneTint
                            )
                            auftrag.leergutRueckgabe.forEach { lg ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${lg.menge}x ${lg.bezeichnung}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${if (!auftrag.isSoftdrink) "-" else ""}${formatEuro(lg.menge * lg.pfandEinzel)}",
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.doneTint
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Bruch-Liste
            if (auftrag.bruchUndZugaben.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cashSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Erfasster Bruch / Zugaben:",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.cashTint
                            )
                            auftrag.bruchUndZugaben.forEach { b ->
                                Text(
                                    text = "${b.menge}x ${b.bezeichnung} (${b.typ})",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // 7. Fahrer-Notiz
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = notizText,
                        onValueChange = {
                            notizText = it
                            onUpdateNotiz(it, dauerhaft)
                        },
                        label = { Text("Fahrer-Bemerkung (Tastatur-Mikrofon nutzen)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_note_input")
                    )
                    if (!auftrag.isSoftdrink) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = dauerhaft,
                                onCheckedChange = {
                                    dauerhaft = it
                                    onUpdateNotiz(notizText, it)
                                }
                            )
                            Text(
                                text = "Notiz dauerhaft für diesen Kunden merken",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        // Untere Summen- & Aktionsleiste
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isRechnung) {
                    Column {
                        Text(
                            text = if (auftrag.isSoftdrink) {
                                "Abgleich für Softdrink2000 – Belegkorrektur im Büro erforderlich."
                            } else {
                                "Waren + Pfand: ${formatEuro(auftrag.warenWertGesamt + auftrag.lieferPfandGesamt)}  |  Rückpfand: -${formatEuro(auftrag.rueckPfandGesamt)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${if (auftrag.isSoftdrink) "Kontrollbetrag" else "Rundsumme"}: ${formatEuro(auftrag.endSummeBrutto)}",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Text(
                        text = "Lieferpfand: ${formatEuro(auftrag.lieferPfandGesamt)}  |  Rückpfand: ${formatEuro(auftrag.rueckPfandGesamt)}",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showLeergutDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = TealPfand, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("detail_pfand_button")
                    ) {
                        Icon(Icons.Rounded.Recycling, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pfand", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { showBruchDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(50.dp)
                            .testTag("detail_bruch_button")
                    ) {
                        Icon(Icons.Rounded.BrokenImage, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Bruch", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                launchPhotoOrMarkDirectly()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.alertTint),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("detail_not_home_button")
                    ) {
                        Icon(Icons.Rounded.PersonOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Nicht da", maxLines = 1)
                    }
                }

                Button(
                    onClick = {
                        if (auftrag.warnungKeinLeergut) {
                            showNoLeergutWarning = true
                        } else {
                            onProceedToAbschluss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldDone, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("detail_complete_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Auftrag abschließen",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BruchDialog(
    positionen: List<AuftragsPosition>,
    onDismiss: () -> Unit,
    onConfirm: (BruchPosition) -> Unit
) {
    var selected by remember { mutableStateOf(positionen.first()) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var menge by remember { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bruch / Zugabe erfassen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    OutlinedButton(
                        onClick = { dropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selected.bezeichnung, maxLines = 1)
                    }
                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        positionen.forEach { pos ->
                            DropdownMenuItem(
                                text = { Text(pos.bezeichnung) },
                                onClick = {
                                    selected = pos
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (menge > 1) menge -= 1 }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Weniger")
                    }
                    Text(
                        text = "$menge Stk.",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    IconButton(onClick = { menge += 1 }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Mehr")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(
                    BruchPosition(
                        artNr = selected.artNr,
                        bezeichnung = selected.bezeichnung,
                        menge = menge,
                        typ = "BRUCH"
                    )
                )
            }) {
                Text("Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}
