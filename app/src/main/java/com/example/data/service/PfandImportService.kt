package com.example.data.service

import com.example.data.model.PfandArtikel
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.round

object PfandImportService {
    fun parse(content: String): List<PfandArtikel> {
        val decoded = runCatching { JSONObject(content) }.getOrElse {
            throw IllegalArgumentException("Die Pfanddatei enthält kein gültiges JSON.")
        }
        val format = decoded.optString("format", "")
        val artikelArr = decoded.opt("artikel")
        if (format != "softdrink2000_pfand_v1" || artikelArr !is JSONArray || artikelArr.length() == 0) {
            throw IllegalArgumentException(
                "Kein gültiger Softdrink2000-Pfandkatalog oder Katalog ist leer."
            )
        }

        val result = mutableListOf<PfandArtikel>()
        val nummern = mutableSetOf<String>()
        for (i in 0 until artikelArr.length()) {
            val entry = artikelArr.opt(i) as? JSONObject
                ?: throw IllegalArgumentException("Ungültiger Pfandartikel im Katalog.")
            val rawNummer = entry.opt("nummer") as? String
            val rawName = entry.opt("bezeichnung") as? String
            val rawPreis = entry.opt("preis") as? Number
            if (rawNummer == null || rawName == null || rawPreis == null) {
                throw IllegalArgumentException("Ungültiger Pfandartikel im Katalog.")
            }
            val nummer = rawNummer.trim()
            val name = rawName.trim()
            val preis = rawPreis.toDouble()
            if (nummer.isEmpty() ||
                name.isEmpty() ||
                !preis.isFinite() ||
                preis < 0.0 ||
                preis > 9_999_999.99 ||
                abs(preis * 100.0 - round(preis * 100.0)) > 0.000001 ||
                !nummern.add(nummer.lowercase())
            ) {
                throw IllegalArgumentException(
                    "Pfandartikel \"$nummer\" ist ungültig oder die Nummer ist doppelt."
                )
            }
            result.add(PfandArtikel(nummer, name, preis))
        }
        return result.toList()
    }
}
