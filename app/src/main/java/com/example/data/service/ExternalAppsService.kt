package com.example.data.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.Auftrag
import com.example.data.model.AuftragsStatus
import com.example.data.model.Kunde

enum class MapsResult(val message: String?) {
    GESTARTET(null),
    KEINE_STOPPS("Keine offenen Stopps vorhanden."),
    UNGUELTIGE_ADRESSE("Für mindestens einen Stopp fehlt die Adresse."),
    URL_ZU_LANG("Die Route ist für einen Maps-Link zu lang. Bitte die Tour aufteilen."),
    FEHLGESCHLAGEN("Google Maps konnte nicht geöffnet werden. Bitte Karten-App oder Browser prüfen.")
}

object ExternalAppsService {

    fun openSortedRoute(context: Context, auftraege: List<Auftrag>): MapsResult {
        val offene = auftraege.filter { it.status != AuftragsStatus.ERLEDIGT }
        if (offene.isEmpty()) return MapsResult.KEINE_STOPPS
        if (offene.any { !it.kunde.hatAdresse }) return MapsResult.UNGUELTIGE_ADRESSE

        val uri = if (offene.size > 10) {
            val builder = Uri.Builder()
                .scheme("https")
                .authority("www.google.com")
                .appendPath("maps")
                .appendPath("dir")
                .appendPath("")
            offene.forEach { builder.appendPath(it.kunde.vollstaendigeAdresse) }
            builder.build()
        } else {
            val builder = Uri.Builder()
                .scheme("https")
                .authority("www.google.com")
                .appendPath("maps")
                .appendPath("dir")
                .appendPath("")
                .appendQueryParameter("api", "1")
                .appendQueryParameter("destination", offene.last().kunde.vollstaendigeAdresse)
                .appendQueryParameter("travelmode", "driving")
            if (offene.size > 1) {
                val waypoints = offene.dropLast(1).joinToString("|") { it.kunde.vollstaendigeAdresse }
                builder.appendQueryParameter("waypoints", waypoints)
            }
            builder.build()
        }

        if (uri.toString().length > 2048) return MapsResult.URL_ZU_LANG
        return if (launchExternalUri(context, uri)) MapsResult.GESTARTET else MapsResult.FEHLGESCHLAGEN
    }

    fun openCustomerNavigation(context: Context, kunde: Kunde): MapsResult {
        if (!kunde.hatAdresse) return MapsResult.UNGUELTIGE_ADRESSE
        val uri = Uri.Builder()
            .scheme("https")
            .authority("www.google.com")
            .appendPath("maps")
            .appendPath("dir")
            .appendPath("")
            .appendQueryParameter("api", "1")
            .appendQueryParameter("destination", kunde.vollstaendigeAdresse)
            .appendQueryParameter("travelmode", "driving")
            .build()
        return if (launchExternalUri(context, uri)) MapsResult.GESTARTET else MapsResult.FEHLGESCHLAGEN
    }

    fun dialCustomer(context: Context, telefon: String): Boolean {
        val clean = telefon.trim()
        if (clean.isEmpty()) return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openWhatsApp(context: Context): Boolean {
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage("com.whatsapp")
            ?: pm.getLaunchIntentForPackage("com.whatsapp.w4b")
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(launchIntent)
                true
            }.getOrDefault(false)
        }
        return false
    }

    fun shareExportBundle(context: Context, bundle: ExportBundle): Boolean {
        if (bundle.files.isEmpty()) return false
        val authority = "${context.packageName}.fileprovider"
        val uris = ArrayList<Uri>(bundle.files.map { file ->
            FileProvider.getUriForFile(context, authority, file)
        })
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_SUBJECT, bundle.subject)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, bundle.subject).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun launchExternalUri(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
