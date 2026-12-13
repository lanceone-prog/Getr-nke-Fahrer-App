package com.example.data.service

import android.content.Context
import com.example.data.model.Auftrag
import com.example.data.model.AuftragsPosition
import com.example.data.model.BelegTyp
import com.example.data.model.Kunde
import com.example.data.model.Tour
import com.example.data.model.ZahlungsArt
import com.example.data.model.formatEuroPlain
import com.example.domain.SoftdrinkAbgleich
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class ExportBundle(
    val files: List<File>,
    val subject: String
)

class TourSyncService(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchTourForDriver(fahrerNummer: String, apiBaseUrl: String): Tour =
        withContext(Dispatchers.IO) {
            if (fahrerNummer == "999") {
                return@withContext createDemoTour(fahrerNummer)
            }

            val trimmedUrl = apiBaseUrl.trim().trimEnd('/')
            if (trimmedUrl.isEmpty()) {
                throw IllegalStateException(
                    "Keine Warenwirtschafts-Server-URL hinterlegt. Bitte unter Pfand-/Server-Verwaltung konfigurieren oder Offline-JSON importieren."
                )
            }
            val parsedBase = trimmedUrl.toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Ungültige Server-URL konfiguriert.")
            if (parsedBase.scheme != "https" && parsedBase.scheme != "http") {
                throw IllegalArgumentException("Server-URL muss mit https:// oder http:// beginnen.")
            }

            val heute = todayIsoDate()
            val url = parsedBase.newBuilder()
                .addPathSegment("touren")
                .addQueryParameter("mitarbeiter_nr", fahrerNummer)
                .addQueryParameter("datum", heute)
                .build()

            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Server antwortete mit Status ${response.code}.")
                }
                val body = response.body?.string()
                    ?: throw IllegalStateException("Leere Antwort vom Server.")
                parseTourForImport(body)
            }
        }

    fun parseTourForImport(content: String): Tour {
        val decoded = runCatching { JSONObject(content) }.getOrElse {
            throw IllegalArgumentException(
                "Die Datei ist kein gültiges JSON. Zahlen müssen einen Dezimalpunkt verwenden."
            )
        }
        val mitarbeiterNr = decoded.opt("mitarbeiter_nr") as? String
        val orders = decoded.opt("auftraege") as? JSONArray
        if (mitarbeiterNr.isNullOrBlank() || orders == null) {
            throw IllegalArgumentException(
                "Tour oder Mitarbeiternummer fehlen in der Importdatei."
            )
        }

        val format = decoded.optString("format", "")
        if (format == "softdrink2000_v2") {
            val tourId = decoded.opt("tour_id") as? String
            val datum = decoded.opt("datum") as? String
            val fahrerName = decoded.opt("fahrer_name") as? String
            if (tourId.isNullOrBlank() || datum == null || fahrerName == null || orders.length() == 0) {
                throw IllegalArgumentException("Tourkopf oder Aufträge sind unvollständig.")
            }

            val katalogPayload = JSONObject().apply {
                put("format", "softdrink2000_pfand_v1")
                put("artikel", decoded.opt("pfand_artikel") ?: JSONArray())
            }
            val katalog = PfandImportService.parse(katalogPayload.toString())

            val ids = mutableSetOf<String>()
            val auftraegeArr = JSONArray()
            val validZahlungsArten = setOf(
                "BAR", "NUR GEGEN BAR", "RECHNUNG", "UEBERWEISUNG",
                "EC_KARTE", "ECKARTE", "EC-KARTE", "ECC-KARTE",
                "LASTSCHRIFT", "BANKEINZUG"
            )

            for (i in 0 until orders.length()) {
                val raw = orders.opt(i) as? JSONObject
                    ?: throw IllegalArgumentException("Ungültiger oder nicht unterstützter Softdrink-Auftrag.")
                val auftragId = raw.opt("auftrag_id") as? String
                val reNr = raw.opt("re_nr") as? Number
                val belegTyp = raw.optString("beleg_typ", "")
                val kunde = raw.opt("kunde") as? JSONObject
                val positionen = raw.opt("positionen") as? JSONArray
                val leergutVorhanden = raw.opt("leergut_vorhanden") as? JSONArray

                if (auftragId.isNullOrBlank() ||
                    !ids.add(auftragId) ||
                    reNr == null ||
                    reNr.toInt() == 0 ||
                    (belegTyp != "RECHNUNG" && belegTyp != "LIEFERSCHEIN") ||
                    kunde == null ||
                    positionen == null ||
                    leergutVorhanden == null ||
                    raw.has("leergut_rueckgabe") ||
                    raw.has("status")
                ) {
                    throw IllegalArgumentException("Ungültiger oder nicht unterstützter Softdrink-Auftrag.")
                }

                if (belegTyp == "LIEFERSCHEIN" &&
                    positionen.length() == 0 &&
                    leergutVorhanden.length() == 0
                ) {
                    throw IllegalArgumentException(
                        "Auftrag $auftragId: Lieferschein muss Positionen oder Leergut enthalten."
                    )
                }

                for (feld in listOf("kdnr", "name", "strasse", "plz", "ort")) {
                    val v = kunde.opt(feld) as? String
                    if (v.isNullOrBlank()) {
                        throw IllegalArgumentException("Auftrag $auftragId: Kunde $feld fehlt.")
                    }
                }
                for (feld in listOf("telefon", "bemerkung")) {
                    if (kunde.opt(feld) !is String) {
                        throw IllegalArgumentException("Auftrag $auftragId: Kunde $feld fehlt.")
                    }
                }

                val rawZahlungsArt = raw.opt("zahlungsart_soll") as? String
                    ?: throw IllegalArgumentException(
                        "Auftrag $auftragId: Zahlungsart fehlt oder ungültiger Typ."
                    )
                val zahlungsArtNorm = ZahlungsArt.normalizeUmlauts(rawZahlungsArt)
                if (zahlungsArtNorm !in validZahlungsArten) {
                    throw IllegalArgumentException(
                        "Auftrag $auftragId: Unbekannte Zahlungsart: $rawZahlungsArt."
                    )
                }

                val workingRaw = JSONObject(raw.toString())
                workingRaw.put("zahlungsart_soll", zahlungsArtNorm)
                val workingPos = workingRaw.getJSONArray("positionen")

                val mengen = mutableListOf<Int>()
                val positionsNummern = mutableSetOf<Int>()
                for (j in 0 until workingPos.length()) {
                    val pos = workingPos.opt(j) as? JSONObject
                        ?: throw IllegalArgumentException("Auftrag $auftragId: Ungültige Position.")
                    val posNr = (pos.opt("pos") as? Number)?.toInt() ?: 0
                    val artNr = pos.opt("artnr") as? String
                    val bez = pos.opt("bezeichnung") as? String
                    val mengeSoll = pos.opt("menge_soll") as? Number
                    if (posNr <= 0 ||
                        !positionsNummern.add(posNr) ||
                        artNr.isNullOrBlank() ||
                        bez.isNullOrBlank() ||
                        mengeSoll == null ||
                        pos.has("menge_ist")
                    ) {
                        throw IllegalArgumentException("Auftrag $auftragId: Ungültige Position.")
                    }
                    if (belegTyp == "RECHNUNG") {
                        if (pos.opt("einzelpreis_brutto") !is Number || pos.opt("pfand_einzel") !is Number) {
                            throw IllegalArgumentException(
                                "Auftrag $auftragId: Position braucht Preise (Rechnung)."
                            )
                        }
                    } else {
                        if (pos.opt("einzelpreis_brutto") !is Number) pos.put("einzelpreis_brutto", 0.0)
                        if (pos.opt("pfand_einzel") !is Number) pos.put("pfand_einzel", 0.0)
                    }
                    mengen.add(mengeSoll.toInt())
                }

                for (j in 0 until leergutVorhanden.length()) {
                    val lg = leergutVorhanden.opt(j) as? JSONObject
                    if (lg == null || lg.opt("gebinde_id") !is String || lg.opt("bezeichnung") !is String) {
                        throw IllegalArgumentException(
                            "Auftrag $auftragId: Ungültiges vorhandenes Leergut."
                        )
                    }
                }

                if (belegTyp == "RECHNUNG") {
                    SoftdrinkAbgleich.kontrollbetragCent(
                        auftrag = workingRaw,
                        gelieferteMengen = mengen,
                        neueRueckgaben = emptyList()
                    )
                }

                val wrapped = JSONObject(workingRaw.toString())
                wrapped.put("softdrink_original", JSONObject(workingRaw.toString()))
                auftraegeArr.put(wrapped)
            }

            val merged = JSONObject(decoded.toString())
            merged.put("auftraege", auftraegeArr)
            merged.put("softdrink_pfandkatalog", JSONArray().apply {
                katalog.forEach { item ->
                    put(JSONObject().apply {
                        put("nummer", item.nummer)
                        put("bezeichnung", item.bezeichnung)
                        put("preis", item.pfand)
                    })
                }
            })
            return Tour.fromJson(merged)
        }

        val hasSoftdrinkOriginal = (0 until orders.length()).any { idx ->
            (orders.opt(idx) as? JSONObject)?.has("softdrink_original") == true
        }
        if ((format.startsWith("softdrink2000_") || hasSoftdrinkOriginal) && format != "softdrink2000_v1") {
            throw IllegalArgumentException(
                "Diese Softdrink-Datei ist keine unterstützte neue Tour."
            )
        }

        var hatSoftdrinkBelege = false
        for (i in 0 until orders.length()) {
            val order = orders.opt(i) as? JSONObject
                ?: throw IllegalArgumentException("Ungültiger Auftrag in der Importdatei.")
            if (order.has("re_nr")) {
                hatSoftdrinkBelege = true
                if (format == "softdrink2000_v1") {
                    SoftdrinkAbgleich.pruefeOriginal(order)
                }
            }
        }
        if (hatSoftdrinkBelege || format == "softdrink2000_v1") {
            throw IllegalArgumentException(
                "Softdrink2000-v1-Belege können nicht sicher abgerechnet werden. Bitte Export im Format softdrink2000_v2 verwenden."
            )
        }

        return Tour.fromJson(decoded)
    }

    suspend fun syncSingleOrder(tourId: String, auftrag: Auftrag, apiBaseUrl: String): Boolean =
        withContext(Dispatchers.IO) {
            val base = apiBaseUrl.trim().trimEnd('/').toHttpUrlOrNull() ?: return@withContext false
            if (base.scheme != "https" && base.scheme != "http") return@withContext false
            runCatching {
                val url = base.newBuilder()
                    .addPathSegment("touren")
                    .addPathSegment(tourId)
                    .addPathSegment("auftraege")
                    .addPathSegment(auftrag.auftragId)
                    .build()
                val body = auftrag.toJson().toString().toRequestBody(jsonMediaType)
                val request = Request.Builder().url(url).post(body).build()
                client.newCall(request).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }

    /**
     * Erstellt die Exportdateien im sicheren App-Cache für Android FileProvider Sharing.
     * Korrigiert: belegerstellung_<fahrer>_<datum>.json wird jetzt auf Android direkt mitgeteilt!
     */
    suspend fun createDayClosingExport(tour: Tour): ExportBundle = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val timestamp = System.currentTimeMillis()
        val safeTourId = tour.tourId.replace(Regex("""[^A-Za-z0-9_-]"""), "_")
        val safeFahrer = tour.fahrerNummer.replace(Regex("""[^A-Za-z0-9_-]"""), "_")
        val safeDatum = tour.datum.replace(Regex("""[^A-Za-z0-9_-]"""), "_")

        if (tour.isSoftdrinkTour) {
            val rueckmeldungFile = File(exportDir, "export_${safeTourId}_$timestamp.json")
            rueckmeldungFile.writeText(erstelleSoftdrinkRueckmeldung(tour).toString(2))

            val kontrolleFile = File(exportDir, "kontrolle_${safeTourId}_$timestamp.txt")
            kontrolleFile.writeText(erstelleSoftdrinkVorschau(tour))

            val files = mutableListOf(rueckmeldungFile, kontrolleFile)

            // Belegerstellung nur wenn Mengenänderungen oder Leergutrückgaben vorliegen
            val belegkorrektionen = erstelleBelegkorrektionen(tour)
            if (belegkorrektionen.length() > 0) {
                val belegFile = File(exportDir, "belegerstellung_${safeFahrer}_$safeDatum.json")
                belegFile.writeText(erstelleBelegerstellungJson(tour, belegkorrektionen).toString(2))
                files.add(belegFile)
            }

            return@withContext ExportBundle(
                files = files,
                subject = "Fahrer-Rückmeldung ${tour.tourId} – keine Verbuchung"
            )
        }

        val jsonFile = File(exportDir, "export_${safeTourId}_$timestamp.json")
        jsonFile.writeText(tour.toJson().toString(2))

        val csv = buildString {
            appendLine("AuftragID;BelegTyp;KdNr;Kunde;Status;ZahlungsartSoll;ZahlungsartIst;EndsummeBrutto")
            tour.auftraege.forEach { a ->
                val escapedName = a.kunde.name.replace("\"", "\"\"")
                appendLine(
                    "${a.auftragId};${a.belegTyp.name};${a.kunde.kdNr};\"$escapedName\";${a.status.name};${a.zahlungsArtSoll.name};${a.zahlungsArtIst.name};${formatEuroPlain(a.endSummeBrutto)}"
                )
            }
        }
        val csvFile = File(exportDir, "export_${safeTourId}_$timestamp.csv")
        csvFile.writeText(csv)

        ExportBundle(
            files = listOf(jsonFile, csvFile),
            subject = "Tagesabschluss Tour ${tour.tourId} (Fahrer ${tour.fahrerNummer})"
        )
    }

    fun erstelleSoftdrinkRueckmeldung(tour: Tour): JSONObject {
        val json = tour.toJson()
        json.put("format", "softdrink2000_rueckmeldung_v2")
        json.remove("tageskasse_bar_soll")
        val auftraege = json.optJSONArray("auftraege") ?: JSONArray()
        for (i in 0 until auftraege.length()) {
            val order = auftraege.optJSONObject(i) ?: continue
            val endSumme = order.remove("endsumme_brutto")
            if (endSumme != null) order.put("kontrollbetrag", endSumme)
            order.remove("positionen_final")
            order.remove("zahlungsart_ist")
        }
        json.put("belegkorrektionen", erstelleBelegkorrektionen(tour))
        return json
    }

    fun erstelleBelegkorrektionen(tour: Tour): JSONArray {
        val korrektionen = JSONArray()
        for (auftrag in tour.auftraege) {
            val orig = auftrag.softdrinkOriginalObj ?: continue
            val hatMengenAenderungen = auftrag.positionen.any { it.mengeIst != it.mengeSoll }
            val hatLeergutRueckgaben = auftrag.leergutRueckgabe.isNotEmpty()
            if (!hatMengenAenderungen && !hatLeergutRueckgaben) continue

            val mengenArr = JSONArray()
            auftrag.positionen.forEachIndexed { idx, pos ->
                if (pos.mengeIst != pos.mengeSoll) {
                    mengenArr.put(JSONObject().apply {
                        put("position_index", idx)
                        put("art_nr", pos.artNr)
                        put("menge_soll", pos.mengeSoll)
                        put("menge_ist", pos.mengeIst)
                        put("menge_differenz", pos.mengeSoll - pos.mengeIst)
                        put("steuersatz_prozent", pos.steuersatz)
                    })
                }
            }

            val leergutArr = JSONArray()
            auftrag.leergutRueckgabe.forEach { lg ->
                leergutArr.put(JSONObject().apply {
                    put("gebinde_id", lg.gebindeId)
                    put("gebinde_bezeichnung", lg.bezeichnung)
                    put("menge", lg.menge)
                    put("pfand_einzel_cent", (lg.pfandEinzel * 100.0).roundToInt())
                    put("lagerbestand_typ", "KUNDENLAGER")
                })
            }

            korrektionen.put(JSONObject().apply {
                put("rechnungsnummer", orig.opt("re_nr"))
                put("auftrag_id", auftrag.auftragId)
                put("kund_nr", auftrag.kunde.kdNr)
                put("kunde_name", auftrag.kunde.name)
                put("fahrer_nummer", tour.fahrerNummer)
                put("rueckmelde_datum", tour.datum)
                put("belegtyp", auftrag.belegTyp.name)
                // Korrigiert: Exakter gerundeter Cent-Wert statt Truncation!
                put("kontrollbetrag_cent", auftrag.endSummeCent)
                put("mengen_aenderungen", mengenArr)
                put("leergut_verbuchungen", leergutArr)
            })
        }
        return korrektionen
    }

    private fun erstelleBelegerstellungJson(tour: Tour, korrektionen: JSONArray): JSONObject {
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val hinweise = JSONArray()
        for (auftrag in tour.auftraege) {
            for (pos in auftrag.positionen) {
                if (pos.mengeIst != pos.mengeSoll) {
                    hinweise.put(
                        "Mengenabweichung: Auftrag ${auftrag.auftragId}, Position ${pos.pos} (Soll: ${pos.mengeSoll}, Ist: ${pos.mengeIst})"
                    )
                }
            }
            if (auftrag.leergutRueckgabe.isNotEmpty()) {
                hinweise.put(
                    "Leergut-Rückgaben: Auftrag ${auftrag.auftragId}, ${auftrag.leergutRueckgabe.size} Gebinde"
                )
            }
            if (auftrag.zahlungsArtIst != auftrag.zahlungsArtSoll) {
                hinweise.put(
                    "Zahlungsart geändert: Auftrag ${auftrag.auftragId} (${auftrag.zahlungsArtSoll.label} -> ${auftrag.zahlungsArtIst.label})"
                )
            }
        }
        return JSONObject().apply {
            put("format", "belegerstellung_v2")
            put("export_datum", tour.datum)
            put("export_zeit", timeStr)
            put("fahrer_nr", tour.fahrerNummer)
            put("fahrer_name", tour.fahrerName)
            put("tour_id", tour.tourId)
            put("ruckmeldungen", korrektionen)
            put("control_summary", JSONObject().apply {
                put("total_auftraege", tour.auftraege.size)
                put("auftraege_mit_aenderungen", korrektionen.length())
                put("hinweise", hinweise)
            })
        }
    }

    fun erstelleSoftdrinkVorschau(tour: Tour): String {
        fun sicher(value: String) = value.replace("\r", " ").replace("\n", " ")
        return buildString {
            appendLine("FAHRER-RUECKMELDUNG V2")
            appendLine("KONTROLLBERICHT - KEINE RECHNUNG UND KEINE VERBUCHUNG")
            appendLine("Tour: ${sicher(tour.tourId)}")
            appendLine("Fahrer: ${sicher(tour.fahrerNummer)}")
            appendLine("Datum: ${sicher(tour.datum)}")
            for (auftrag in tour.auftraege) {
                val orig = auftrag.softdrinkOriginalObj
                    ?: throw IllegalStateException("Die Tour enthält einen Auftrag ohne Softdrink-Originaldaten.")
                appendLine()
                appendLine("Auftrag: ${sicher(auftrag.auftragId)} | Rechnung: ${orig.opt("re_nr")} | Status: ${auftrag.status.name}")
                appendLine("Kunde: ${sicher(auftrag.kunde.kdNr)} ${sicher(auftrag.kunde.name)}")
                appendLine("Zahlungsart ursprünglich: ${auftrag.zahlungsArtSoll.label}")
                appendLine("Positionen (Ist-Menge nur bei erledigtem Auftrag bestätigt):")
                for (pos in auftrag.positionen) {
                    appendLine("  ${sicher(pos.artNr)} ${sicher(pos.bezeichnung)}: bestellt ${pos.mengeSoll}, Ist-Menge ${pos.mengeIst}")
                }
                appendLine("Bereits gebuchtes Leergut (im Originalbetrag enthalten):")
                for (item in auftrag.softdrinkVorhandenesLeergut) {
                    appendLine("  ${sicher(item.gebindeId)} ${sicher(item.bezeichnung)}: ${item.menge}, Ausgangswert ${formatEuroPlain(item.betragGesamt)} EUR")
                }
                appendLine("Neue Rückgaben (Katalogwerte vor Steuerbehandlung):")
                for (item in auftrag.leergutRueckgabe) {
                    appendLine("  ${sicher(item.gebindeId)} ${sicher(item.bezeichnung)}: ${item.menge} x ${formatEuroPlain(item.pfandEinzel)} EUR")
                }
                appendLine("Kontrollbetrag: ${formatEuroPlain(auftrag.endSummeBrutto)} EUR")
                appendLine("Fahrernotiz: ${sicher(auftrag.fahrerNotiz)}")
                appendLine("Belegkorrektur und Buchung separat in Softdrink2000 prüfen.")
            }
        }
    }

    fun createDemoTour(fahrerNr: String): Tour = Tour(
        tourId = "TOUR-2026-01",
        datum = todayIsoDate(),
        fahrerNummer = fahrerNr,
        fahrerName = "Max Mustermann (Demo)",
        auftraege = listOf(
            Auftrag(
                auftragId = "RE-2026-1001",
                belegTyp = BelegTyp.RECHNUNG,
                zahlungsArtSoll = ZahlungsArt.BAR,
                sortIndex = 0,
                kunde = Kunde(
                    kdNr = "11166",
                    name = "Alpha Getränke · Lorenz Huber",
                    strasse = "Bretonischer Ring 12",
                    plz = "85630",
                    ort = "Grasbrunn",
                    telefon = "+49 89 123456",
                    bemerkung = "Hintereingang nutzen, Pfand steht links im Hof."
                ),
                positionen = listOf(
                    AuftragsPosition(
                        pos = 1,
                        artNr = "1010",
                        bezeichnung = "Helles Vollbier 20x0,5l",
                        mengeSoll = 8,
                        einzelPreisBrutto = 16.90,
                        pfandEinzel = 3.10
                    ),
                    AuftragsPosition(
                        pos = 2,
                        artNr = "2040",
                        bezeichnung = "Mineralwasser Classic 12x0,7l",
                        mengeSoll = 5,
                        einzelPreisBrutto = 6.50,
                        pfandEinzel = 3.30
                    )
                )
            ),
            Auftrag(
                auftragId = "LS-2026-1002",
                belegTyp = BelegTyp.LIEFERSCHEIN,
                zahlungsArtSoll = ZahlungsArt.RECHNUNG,
                sortIndex = 1,
                kunde = Kunde(
                    kdNr = "11204",
                    name = "Gasthof zum Hirsch",
                    strasse = "Kirchenstraße 4",
                    plz = "85630",
                    ort = "Grasbrunn",
                    telefon = "+49 89 987654",
                    bemerkung = "Lieferschein – keine Preise auf Beleg! Kellerluke."
                ),
                positionen = listOf(
                    AuftragsPosition(
                        pos = 1,
                        artNr = "1010",
                        bezeichnung = "Helles Vollbier 20x0,5l",
                        mengeSoll = 12,
                        einzelPreisBrutto = 16.90,
                        pfandEinzel = 3.10
                    ),
                    AuftragsPosition(
                        pos = 2,
                        artNr = "3015",
                        bezeichnung = "Apfelschorle 12x0,7l",
                        mengeSoll = 4,
                        einzelPreisBrutto = 9.80,
                        pfandEinzel = 3.30
                    )
                )
            ),
            Auftrag(
                auftragId = "RE-2026-1003",
                belegTyp = BelegTyp.RECHNUNG,
                zahlungsArtSoll = ZahlungsArt.RECHNUNG,
                sortIndex = 2,
                kunde = Kunde(
                    kdNr = "11310",
                    name = "Büro-Service TechPark",
                    strasse = "Am Technologiepark 8",
                    plz = "85630",
                    ort = "Grasbrunn",
                    bemerkung = "Anmeldung am Empfang, 2. OG mit Lastenaufzug."
                ),
                positionen = listOf(
                    AuftragsPosition(
                        pos = 1,
                        artNr = "2040",
                        bezeichnung = "Mineralwasser Classic 12x0,7l",
                        mengeSoll = 10,
                        einzelPreisBrutto = 6.50,
                        pfandEinzel = 3.30
                    )
                )
            )
        )
    )

    private fun todayIsoDate(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
