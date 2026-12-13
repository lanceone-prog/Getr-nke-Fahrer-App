package com.example.data.service

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Base64
import com.example.data.model.Auftrag
import com.example.data.model.BelegTyp
import com.example.data.model.formatEuroPlain
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Erzeugt einen 80mm-Bon / Lieferbeleg als echtes PDF und startet den Android-Druckdialog.
 */
object BelegPrintService {
    fun printAuftrag(context: Context, auftrag: Auftrag): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        val jobName = "Beleg_${auftrag.auftragId}"
        val adapter = BelegPrintAdapter(auftrag)
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
        return true
    }

    private class BelegPrintAdapter(private val auftrag: Auftrag) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder("beleg_${auftrag.auftragId}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val isRechnung = auftrag.belegTyp == BelegTyp.RECHNUNG
            val pageWidth = 226 // ~80mm bei 72dpi
            val lineCount = 16 + auftrag.belegPositionenMitStorno.size * 2 +
                auftrag.leergutRueckgabe.size * 2 + (if (auftrag.unterschriftBase64 != null) 8 else 0)
            val pageHeight = maxOf(340, lineCount * 14 + 40)

            val pdf = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas

                val boldPaint = Paint().apply {
                    color = Color.BLACK
                    textSize = 10f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    isAntiAlias = true
                }
                val normalPaint = Paint().apply {
                    color = Color.BLACK
                    textSize = 8.5f
                    typeface = Typeface.MONOSPACE
                    isAntiAlias = true
                }
                val linePaint = Paint().apply {
                    color = Color.DKGRAY
                    strokeWidth = 0.8f
                }

                var y = 18f
                val left = 10f
                val right = pageWidth - 10f

                fun drawTextLine(text: String, paint: Paint = normalPaint, step: Float = 12f) {
                    val maxChars = if (paint == boldPaint) 30 else 36
                    var remaining = text
                    while (remaining.isNotEmpty()) {
                        val chunk = if (remaining.length > maxChars) {
                            remaining.substring(0, maxChars)
                        } else {
                            remaining
                        }
                        canvas.drawText(chunk, left, y, paint)
                        y += step
                        remaining = if (remaining.length > maxChars) remaining.substring(maxChars) else ""
                    }
                }

                fun drawDivider() {
                    y += 2f
                    canvas.drawLine(left, y, right, y, linePaint)
                    y += 10f
                }

                val titel = when {
                    auftrag.isSoftdrink -> "LIEFERBESTAETIGUNG"
                    isRechnung -> "RECHNUNG / LIEFERSCHEIN"
                    else -> "LIEFERSCHEIN"
                }
                drawTextLine(titel, boldPaint, 13f)
                if (auftrag.isSoftdrink) {
                    drawTextLine("KEINE RECHNUNG", boldPaint, 12f)
                }
                drawTextLine("Beleg-Nr: ${auftrag.auftragId}")
                auftrag.softdrinkReNr?.let { drawTextLine("Original-RE: $it") }
                val dateStr = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())
                drawTextLine("Datum: $dateStr")
                drawDivider()

                drawTextLine(auftrag.kunde.name, boldPaint)
                drawTextLine(auftrag.kunde.vollstaendigeAdresse)
                drawDivider()

                for (p in auftrag.belegPositionenMitStorno) {
                    val qty = if (p.isAutoMinusPosition) p.mengeIst else p.mengeSoll
                    drawTextLine("${qty}x ${p.bezeichnung}")
                    if (!auftrag.isSoftdrink) {
                        val sumText = if (isRechnung) {
                            "${formatEuroPlain(qty * (p.einzelPreisBrutto + p.pfandEinzel))} EUR"
                        } else {
                            "${formatEuroPlain(qty * p.pfandEinzel)} EUR Pfand"
                        }
                        val w = normalPaint.measureText(sumText)
                        canvas.drawText(sumText, right - w, y - 2f, normalPaint)
                        y += 10f
                    }
                }

                if (auftrag.leergutRueckgabe.isNotEmpty()) {
                    drawDivider()
                    drawTextLine("Rueckpfand / Leergut:", boldPaint)
                    for (lg in auftrag.leergutRueckgabe) {
                        drawTextLine("${lg.menge}x ${lg.bezeichnung}")
                        if (!auftrag.isSoftdrink) {
                            val sumText = "-${formatEuroPlain(lg.menge * lg.pfandEinzel)} EUR"
                            val w = normalPaint.measureText(sumText)
                            canvas.drawText(sumText, right - w, y - 2f, normalPaint)
                            y += 10f
                        }
                    }
                }

                drawDivider()
                when {
                    auftrag.isSoftdrink -> {
                        drawTextLine(
                            "Kontrollbetrag: ${formatEuroPlain(auftrag.endSummeBrutto)} EUR",
                            boldPaint
                        )
                        drawTextLine("Keine Zahlungsaufforderung.")
                        drawTextLine("Korrektur in Softdrink2000 noetig.")
                    }
                    isRechnung -> {
                        drawTextLine(
                            "ENDSUMME: ${formatEuroPlain(auftrag.endSummeBrutto)} EUR",
                            boldPaint,
                            14f
                        )
                        drawTextLine("Zahlungsart: ${auftrag.zahlungsArtIst.label}")
                    }
                    else -> {
                        drawTextLine("Lieferpfand: ${formatEuroPlain(auftrag.lieferPfandGesamt)} EUR")
                        drawTextLine("Rueckpfand: ${formatEuroPlain(auftrag.rueckPfandGesamt)} EUR")
                    }
                }

                auftrag.unterschriftBase64?.let { b64 ->
                    val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                    val bmp = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                    if (bmp != null) {
                        y += 8f
                        drawTextLine("Unterschrift Kunde:", boldPaint)
                        val targetRect = RectF(left, y, right, y + 48f)
                        canvas.drawBitmap(bmp, null, targetRect, null)
                        bmp.recycle()
                    }
                }

                pdf.finishPage(page)
                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdf.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                pdf.close()
            }
        }
    }
}
