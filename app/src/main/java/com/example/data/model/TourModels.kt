package com.example.data.model

import com.example.domain.SoftdrinkAbgleich
import com.example.domain.SoftdrinkRueckgabe
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class BelegTyp(val label: String) {
    RECHNUNG("Rechnung"),
    LIEFERSCHEIN("Lieferschein")
}

enum class ZahlungsArt(val label: String, val jsonCode: String) {
    BAR("BAR", "BAR"),
    RECHNUNG("Rechnung", "RECHNUNG"),
    EC_KARTE("EC-Karte", "ECKARTE"),
    LASTSCHRIFT("Lastschrift", "LASTSCHRIFT");

    companion object {
        fun parse(raw: String?): ZahlungsArt {
            return when (normalizeUmlauts(raw ?: "")) {
                "BAR", "NUR GEGEN BAR" -> BAR
                "EC_KARTE", "ECKARTE", "EC-KARTE", "ECC-KARTE" -> EC_KARTE
                "LASTSCHRIFT", "BANKEINZUG" -> LASTSCHRIFT
                "UEBERWEISUNG", "RECHNUNG" -> RECHNUNG
                else -> RECHNUNG
            }
        }

        fun normalizeUmlauts(value: String): String =
            value
                .replace("ÃœBERWEISUNG", "UEBERWEISUNG")
                .replace("Ü", "UE")
                .replace("ü", "ue")
                .replace("Ö", "OE")
                .replace("ö", "oe")
                .replace("Ä", "AE")
                .replace("ä", "ae")
                .replace("ß", "ss")
                .trim()
                .uppercase()
    }
}

enum class AuftragsStatus(val label: String) {
    OFFEN("Offen"),
    ERLEDIGT("Erledigt"),
    NICHT_ANGETROFFEN("Nicht angetroffen");

    companion object {
        fun parse(raw: String?): AuftragsStatus =
            when (raw?.trim()?.uppercase()) {
                "ERLEDIGT" -> ERLEDIGT
                "NICHTANGETROFFEN", "NICHT_ANGETROFFEN" -> NICHT_ANGETROFFEN
                else -> OFFEN
            }
    }
}

data class Kunde(
    val kdNr: String,
    val name: String,
    val strasse: String,
    val plz: String,
    val ort: String,
    val telefon: String = "",
    val bemerkung: String = ""
) {
    val vollstaendigeAdresse: String
        get() = "$strasse, $plz $ort"

    val hatAdresse: Boolean
        get() = strasse.isNotBlank() || plz.isNotBlank() || ort.isNotBlank()

    fun toJson(): JSONObject = JSONObject().apply {
        put("kdnr", kdNr)
        put("name", name)
        put("strasse", strasse)
        put("plz", plz)
        put("ort", ort)
        put("telefon", telefon)
        put("bemerkung", bemerkung)
    }

    companion object {
        fun fromJson(json: JSONObject?): Kunde = Kunde(
            kdNr = json?.optString("kdnr", "") ?: "",
            name = json?.optString("name", "") ?: "",
            strasse = json?.optString("strasse", "") ?: "",
            plz = json?.optString("plz", "") ?: "",
            ort = json?.optString("ort", "") ?: "",
            telefon = json?.optString("telefon", "") ?: "",
            bemerkung = json?.optString("bemerkung", "") ?: ""
        )
    }
}

data class AuftragsPosition(
    val pos: Int,
    val artNr: String,
    val bezeichnung: String,
    val mengeSoll: Int,
    val mengeIst: Int = mengeSoll,
    val einzelPreisBrutto: Double,
    val pfandEinzel: Double,
    val steuersatz: Double = 19.0,
    val isAutoMinusPosition: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("pos", pos)
        put("artnr", artNr)
        put("bezeichnung", bezeichnung)
        put("menge_soll", mengeSoll)
        put("menge_ist", mengeIst)
        put("einzelpreis_brutto", einzelPreisBrutto)
        put("pfand_einzel", pfandEinzel)
        put("steuersatz", steuersatz)
        put("is_storno_position", isAutoMinusPosition)
    }

    companion object {
        fun fromJson(json: JSONObject): AuftragsPosition {
            val soll = json.optInt("menge_soll", 0)
            val ist = if (json.has("menge_ist") && !json.isNull("menge_ist")) {
                json.optInt("menge_ist", soll)
            } else {
                soll
            }
            return AuftragsPosition(
                pos = json.optInt("pos", 0),
                artNr = json.optString("artnr", ""),
                bezeichnung = json.optString("bezeichnung", ""),
                mengeSoll = soll,
                mengeIst = ist,
                einzelPreisBrutto = json.optDouble("einzelpreis_brutto", 0.0),
                pfandEinzel = json.optDouble("pfand_einzel", 0.0),
                steuersatz = json.optDouble("steuersatz", 19.0),
                isAutoMinusPosition = json.optBoolean("is_storno_position", false)
            )
        }
    }
}

data class LeergutPosition(
    val gebindeId: String,
    val bezeichnung: String,
    val menge: Int,
    val pfandEinzel: Double
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("gebinde_id", gebindeId)
        put("bezeichnung", bezeichnung)
        put("menge", menge)
        put("pfand_einzel", pfandEinzel)
        put("pfand_gesamt", ((menge * pfandEinzel) * 100.0).roundToInt() / 100.0)
    }

    companion object {
        fun fromJson(json: JSONObject): LeergutPosition = LeergutPosition(
            gebindeId = json.optString("gebinde_id", ""),
            bezeichnung = json.optString("bezeichnung", ""),
            menge = json.optInt("menge", 0),
            pfandEinzel = json.optDouble("pfand_einzel", 0.0)
        )
    }
}

data class BruchPosition(
    val artNr: String,
    val bezeichnung: String,
    val menge: Int,
    val typ: String = "BRUCH"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("artnr", artNr)
        put("bezeichnung", bezeichnung)
        put("menge", menge)
        put("typ", typ)
    }

    companion object {
        fun fromJson(json: JSONObject): BruchPosition = BruchPosition(
            artNr = json.optString("artnr", ""),
            bezeichnung = json.optString("bezeichnung", ""),
            menge = json.optInt("menge", 0),
            typ = json.optString("typ", "BRUCH")
        )
    }
}

data class VorhandenesLeergut(
    val gebindeId: String,
    val bezeichnung: String,
    val menge: Int,
    val betragGesamt: Double
)

data class Auftrag(
    val auftragId: String,
    val belegTyp: BelegTyp,
    val kunde: Kunde,
    val zahlungsArtSoll: ZahlungsArt,
    val zahlungsArtIst: ZahlungsArt = zahlungsArtSoll,
    val status: AuftragsStatus = AuftragsStatus.OFFEN,
    val sortIndex: Int = 0,
    val positionen: List<AuftragsPosition>,
    val leergutRueckgabe: List<LeergutPosition> = emptyList(),
    val bruchUndZugaben: List<BruchPosition> = emptyList(),
    val softdrinkOriginalJson: String? = null,
    val fahrerNotiz: String = "",
    val notizDauerhaftMerken: Boolean = false,
    val unterschriftBase64: String? = null,
    val fotoPfad: String? = null,
    val abgeschlossenUm: String? = null
) {
    val isSoftdrink: Boolean
        get() = softdrinkOriginalJson != null

    val softdrinkOriginalObj: JSONObject?
        get() = softdrinkOriginalJson?.let { runCatching { JSONObject(it) }.getOrNull() }

    val softdrinkReNr: Int?
        get() = softdrinkOriginalObj?.let { if (it.has("re_nr")) it.optInt("re_nr") else null }

    val softdrinkVorhandenesLeergut: List<VorhandenesLeergut>
        get() {
            val arr = softdrinkOriginalObj?.optJSONArray("leergut_vorhanden") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    add(
                        VorhandenesLeergut(
                            gebindeId = item.optString("gebinde_id", ""),
                            bezeichnung = item.optString("bezeichnung", ""),
                            menge = item.optInt("menge", 0),
                            betragGesamt = item.optDouble("betrag_gesamt", 0.0)
                        )
                    )
                }
            }
        }

    val stornoMinusPositionen: List<AuftragsPosition>
        get() = positionen.filter { it.mengeIst < it.mengeSoll }.map { p ->
            val diff = p.mengeIst - p.mengeSoll
            AuftragsPosition(
                pos = 999,
                artNr = p.artNr,
                bezeichnung = "STORNO / FEHLMENGE: ${p.bezeichnung}",
                mengeSoll = diff,
                mengeIst = diff,
                einzelPreisBrutto = p.einzelPreisBrutto,
                pfandEinzel = p.pfandEinzel,
                steuersatz = p.steuersatz,
                isAutoMinusPosition = true
            )
        }

    val belegPositionenMitStorno: List<AuftragsPosition>
        get() = positionen + stornoMinusPositionen

    val warenWertGesamt: Double
        get() {
            if (belegTyp == BelegTyp.LIEFERSCHEIN) return 0.0
            return positionen.sumOf { it.mengeIst * it.einzelPreisBrutto }
        }

    val lieferPfandGesamt: Double
        get() = positionen.sumOf { it.mengeIst * it.pfandEinzel }

    val rueckPfandGesamt: Double
        get() = leergutRueckgabe.sumOf { it.menge * it.pfandEinzel }

    val endSummeCent: Int
        get() {
            if (belegTyp == BelegTyp.LIEFERSCHEIN) return 0
            val orig = softdrinkOriginalObj
            if (orig != null) {
                return SoftdrinkAbgleich.kontrollbetragCent(
                    auftrag = orig,
                    gelieferteMengen = positionen.map { it.mengeIst },
                    neueRueckgaben = leergutRueckgabe.map {
                        SoftdrinkRueckgabe(
                            menge = it.menge,
                            einzelpreisCent = (it.pfandEinzel * 100.0).roundToInt()
                        )
                    }
                )
            }
            return ((warenWertGesamt + lieferPfandGesamt - rueckPfandGesamt) * 100.0).roundToInt()
        }

    val endSummeBrutto: Double
        get() = endSummeCent / 100.0

    val warnungKeinLeergut: Boolean
        get() {
            val geliefert = positionen.sumOf { it.mengeIst }
            val leergut = leergutRueckgabe.sumOf { it.menge }
            return geliefert > 0 && leergut == 0
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("auftrag_id", auftragId)
        softdrinkOriginalObj?.let { put("softdrink_original", it) }
        put("beleg_typ", belegTyp.name)
        put("zahlungsart_soll", zahlungsArtSoll.jsonCode)
        put("zahlungsart_ist", zahlungsArtIst.jsonCode)
        put("status", status.name)
        put("sort_index", sortIndex)
        put("kunde", kunde.toJson())
        put("positionen", JSONArray().apply { positionen.forEach { put(it.toJson()) } })
        put("positionen_final", JSONArray().apply { belegPositionenMitStorno.forEach { put(it.toJson()) } })
        put("leergut_rueckgabe", JSONArray().apply { leergutRueckgabe.forEach { put(it.toJson()) } })
        put("bruch_und_zugaben", JSONArray().apply { bruchUndZugaben.forEach { put(it.toJson()) } })
        put("endsumme_brutto", endSummeCent / 100.0)
        put("fahrer_notiz", fahrerNotiz)
        put("notiz_dauerhaft_merken", notizDauerhaftMerken)
        if (unterschriftBase64 != null) put("unterschrift_base64", unterschriftBase64)
        if (fotoPfad != null) put("foto_pfad", fotoPfad)
        if (abgeschlossenUm != null) put("abgeschlossen_um", abgeschlossenUm)
    }

    companion object {
        fun fromJson(json: JSONObject): Auftrag {
            val posArr = json.optJSONArray("positionen")
                ?: json.optJSONArray("positionen_final")
                ?: JSONArray()
            val positionen = buildList {
                for (i in 0 until posArr.length()) {
                    val item = posArr.optJSONObject(i) ?: continue
                    if (!item.optBoolean("is_storno_position", false)) {
                        add(AuftragsPosition.fromJson(item))
                    }
                }
            }
            val lgArr = json.optJSONArray("leergut_rueckgabe") ?: JSONArray()
            val leergut = buildList {
                for (i in 0 until lgArr.length()) {
                    lgArr.optJSONObject(i)?.let { add(LeergutPosition.fromJson(it)) }
                }
            }
            val bruchArr = json.optJSONArray("bruch_und_zugaben") ?: JSONArray()
            val bruch = buildList {
                for (i in 0 until bruchArr.length()) {
                    bruchArr.optJSONObject(i)?.let { add(BruchPosition.fromJson(it)) }
                }
            }
            val soll = ZahlungsArt.parse(json.optString("zahlungsart_soll", "RECHNUNG"))
            val ist = if (json.has("zahlungsart_ist") && !json.isNull("zahlungsart_ist")) {
                ZahlungsArt.parse(json.optString("zahlungsart_ist"))
            } else {
                soll
            }
            val sdOrig = json.optJSONObject("softdrink_original")?.toString()
            return Auftrag(
                auftragId = json.optString("auftrag_id", ""),
                belegTyp = if (json.optString("beleg_typ", "").uppercase() == "LIEFERSCHEIN") {
                    BelegTyp.LIEFERSCHEIN
                } else {
                    BelegTyp.RECHNUNG
                },
                kunde = Kunde.fromJson(json.optJSONObject("kunde")),
                zahlungsArtSoll = soll,
                zahlungsArtIst = ist,
                status = AuftragsStatus.parse(json.optString("status", "OFFEN")),
                sortIndex = json.optInt("sort_index", 0),
                positionen = positionen,
                leergutRueckgabe = leergut,
                bruchUndZugaben = bruch,
                softdrinkOriginalJson = sdOrig,
                fahrerNotiz = json.optString("fahrer_notiz", ""),
                notizDauerhaftMerken = json.optBoolean("notiz_dauerhaft_merken", false),
                unterschriftBase64 = json.optString("unterschrift_base64", "").ifBlank { null },
                fotoPfad = json.optString("foto_pfad", "").ifBlank { null },
                abgeschlossenUm = json.optString("abgeschlossen_um", "").ifBlank { null }
            )
        }
    }
}

data class Tour(
    val tourId: String,
    val datum: String,
    val fahrerNummer: String,
    val fahrerName: String,
    val kilometerStart: Int? = null,
    val abfahrtCheckOk: Boolean = false,
    val auftraege: List<Auftrag>,
    val softdrinkPfandkatalog: List<PfandArtikel>? = null
) {
    val isSoftdrinkTour: Boolean
        get() = softdrinkPfandkatalog != null

    val tagesKasseBarCent: Int
        get() = auftraege
            .filter {
                it.status == AuftragsStatus.ERLEDIGT &&
                    it.belegTyp == BelegTyp.RECHNUNG &&
                    !it.isSoftdrink &&
                    it.zahlungsArtIst == ZahlungsArt.BAR
            }
            .sumOf { it.endSummeCent }

    val tagesKasseBar: Double
        get() = tagesKasseBarCent / 100.0

    fun toJson(): JSONObject = JSONObject().apply {
        put("tour_id", tourId)
        put("datum", datum)
        put("mitarbeiter_nr", fahrerNummer)
        put("fahrer_name", fahrerName)
        if (softdrinkPfandkatalog != null) {
            put("softdrink_pfandkatalog", JSONArray().apply {
                softdrinkPfandkatalog.forEach { a ->
                    put(JSONObject().apply {
                        put("nummer", a.nummer)
                        put("bezeichnung", a.bezeichnung)
                        put("preis", a.pfand)
                    })
                }
            })
        }
        if (kilometerStart != null) put("kilometer_start", kilometerStart)
        put("abfahrt_check_ok", abfahrtCheckOk)
        put("tageskasse_bar_soll", tagesKasseBarCent / 100.0)
        put("auftraege", JSONArray().apply { auftraege.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(json: JSONObject): Tour {
            val pfandArr = json.optJSONArray("softdrink_pfandkatalog")
            val pfandKatalog = pfandArr?.let { arr ->
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        add(
                            PfandArtikel(
                                nummer = item.optString("nummer", ""),
                                bezeichnung = item.optString("bezeichnung", ""),
                                pfand = item.optDouble("preis", 0.0)
                            )
                        )
                    }
                }
            }
            val ordersArr = json.optJSONArray("auftraege") ?: JSONArray()
            val auftraege = buildList {
                for (i in 0 until ordersArr.length()) {
                    ordersArr.optJSONObject(i)?.let { add(Auftrag.fromJson(it)) }
                }
            }
            return Tour(
                tourId = json.optString("tour_id", ""),
                datum = json.optString("datum", ""),
                fahrerNummer = json.optString("mitarbeiter_nr", ""),
                fahrerName = json.optString("fahrer_name", ""),
                kilometerStart = if (json.has("kilometer_start") && !json.isNull("kilometer_start")) {
                    json.optInt("kilometer_start")
                } else {
                    null
                },
                abfahrtCheckOk = json.optBoolean("abfahrt_check_ok", false),
                auftraege = auftraege,
                softdrinkPfandkatalog = pfandKatalog
            )
        }
    }
}

data class FahrerData(
    val id: Long = 0,
    val nummer: String,
    val name: String,
    val telefon: String,
    val erstelltAm: String,
    val aktualisiertAm: String
)
