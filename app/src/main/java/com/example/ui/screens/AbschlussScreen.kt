package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.model.Auftrag
import com.example.data.model.BelegTyp
import com.example.data.model.ZahlungsArt
import com.example.data.model.formatEuro
import com.example.ui.theme.EmeraldDone
import com.example.ui.theme.LocalLogisticsPalette
import com.example.ui.theme.MonoFontFamily
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AbschlussScreen(
    auftrag: Auftrag,
    onBack: () -> Unit,
    onComplete: (ZahlungsArt, String?, Boolean) -> Unit
) {
    BackHandler(onBack = onBack)

    val palette = LocalLogisticsPalette.current
    val isRechnung = auftrag.belegTyp == BelegTyp.RECHNUNG

    var selectedZahlungsArt by remember(auftrag.auftragId) { mutableStateOf(auftrag.zahlungsArtIst) }
    var gegebenText by remember(auftrag.auftragId) { mutableStateOf("") }
    val gegebenVal = gegebenText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val wechselgeld = (gegebenVal - auftrag.endSummeBrutto).coerceAtLeast(0.0)

    // Touch-Unterschrift-Pfade
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize(1, 1)) }

    fun renderSignatureToBase64(): String? {
        if (strokes.isEmpty()) return null
        val w = padSize.width.coerceIn(200, 900)
        val h = padSize.height.coerceIn(100, 400)
        val scaleX = w.toFloat() / padSize.width.coerceAtLeast(1)
        val scaleY = h.toFloat() / padSize.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        canvas.drawColor(AndroidColor.WHITE)
        val paint = AndroidPaint().apply {
            color = AndroidColor.BLACK
            strokeWidth = 5f
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
            isAntiAlias = true
        }
        strokes.forEach { pts ->
            if (pts.size >= 2) {
                val p = AndroidPath()
                p.moveTo(pts.first().x * scaleX, pts.first().y * scaleY)
                for (i in 1 until pts.size) {
                    p.lineTo(pts[i].x * scaleX, pts[i].y * scaleY)
                }
                canvas.drawPath(p, paint)
            }
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        bmp.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (auftrag.isSoftdrink) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.cashSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Kontrollbetrag: ${formatEuro(auftrag.endSummeBrutto)}",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.cashTint
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Keine Zahlungsaufforderung: Rechnung und Rückgaben müssen zuerst in Softdrink2000 geprüft und korrigiert werden.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        if (isRechnung && !auftrag.isSoftdrink) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        if (palette.isHighContrast) 2.dp else 1.dp,
                        palette.glassBorder,
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Zu zahlende Rundsumme",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatEuro(auftrag.endSummeBrutto),
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Text(
                        text = "Zahlungsweise vor Ort:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ZahlungsArt.entries.forEach { option ->
                            FilterChip(
                                selected = selectedZahlungsArt == option,
                                onClick = { selectedZahlungsArt = option },
                                label = { Text(option.label) },
                                modifier = Modifier.testTag("payment_chip_${option.name}")
                            )
                        }
                    }

                    if (selectedZahlungsArt == ZahlungsArt.BAR) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = gegebenText,
                                onValueChange = { gegebenText = it },
                                label = { Text("Kunde gibt (€)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cash_given_input")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Wechselgeld",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatEuro(wechselgeld),
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.doneTint
                                )
                            }
                        }
                    }
                }
            }
        }

        // Unterschrift-Feld
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Unterschrift Kunde:",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = {
                        strokes.clear()
                        currentStroke = emptyList()
                    },
                    modifier = Modifier.testTag("signature_clear_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Löschen")
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .onSizeChanged { padSize = it }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                currentStroke = listOf(offset)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                currentStroke = currentStroke + change.position
                            },
                            onDragEnd = {
                                if (currentStroke.size >= 2) {
                                    strokes.add(currentStroke)
                                }
                                currentStroke = emptyList()
                            },
                            onDragCancel = { currentStroke = emptyList() }
                        )
                    }
                    .testTag("signature_pad")
            ) {
                if (strokes.isEmpty() && currentStroke.isEmpty()) {
                    Text(
                        text = "Hier mit Finger oder Stift unterschreiben",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val all = strokes + listOfNotNull(currentStroke.takeIf { it.size >= 2 })
                    all.forEach { pts ->
                        val path = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 1 until pts.size) {
                                lineTo(pts[i].x, pts[i].y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = Color.Black,
                            style = Stroke(
                                width = 6f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        OutlinedButton(
            onClick = {
                onComplete(selectedZahlungsArt, renderSignatureToBase64(), false)
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("abschluss_save_only_button")
        ) {
            Icon(Icons.Rounded.Save, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Nur speichern & abschließen", style = MaterialTheme.typography.titleMedium)
        }

        Button(
            onClick = {
                onComplete(selectedZahlungsArt, renderSignatureToBase64(), true)
            },
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldDone, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("abschluss_print_button")
        ) {
            Icon(Icons.Rounded.Print, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Abschließen & Beleg drucken",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
