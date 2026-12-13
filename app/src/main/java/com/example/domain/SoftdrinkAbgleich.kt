package com.example.domain

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger

data class SoftdrinkRueckgabe(
    val menge: Int,
    val einzelpreisCent: Int
)

/**
 * Exakter BigInteger-Abgleich für Softdrink2000-Belege (1:1 Port aus Dart).
 * Berechnet Kontrollbeträge in Cent ohne Rundungsverlust; erzeugt keinen Steuerbeleg.
 */
object SoftdrinkAbgleich {
    private val BASIS = BigInteger.valueOf(10_000L)
    private val DIVISOR = BigInteger.valueOf(1_000_000L)
    private val TWO = BigInteger.valueOf(2L)
    private val NUMBER_PATTERN = Regex("""^(\d+)(?:\.(\d+))?$""")

    private fun wert(value: Any?, stellen: Int, feld: String): BigInteger {
        if (value == null || value === JSONObject.NULL || value !is Number) {
            throw IllegalArgumentException("Ungültiger Wert für $feld.")
        }
        val d = value.toDouble()
        if (!d.isFinite() || d < 0.0) {
            throw IllegalArgumentException("Ungültiger Wert für $feld.")
        }
        val text = BigDecimal(value.toString()).stripTrailingZeros().toPlainString()
        val match = NUMBER_PATTERN.matchEntire(text)
            ?: throw IllegalArgumentException("Ungültiger Wert für $feld.")
        val vorkomma = match.groupValues[1]
        val nachkomma = match.groupValues[2]
        if (vorkomma.length > 9) {
            throw IllegalArgumentException("Ungültiger Wert für $feld.")
        }
        if (nachkomma.length > stellen) {
            throw IllegalArgumentException("Zu viele Nachkommastellen für $feld.")
        }
        return BigInteger(vorkomma + nachkomma.padEnd(stellen, '0'))
    }

    private fun objekt(value: Any?, feld: String): JSONObject {
        if (value !is JSONObject) {
            throw IllegalArgumentException("$feld fehlt oder ist ungültig.")
        }
        return value
    }

    private fun intWert(obj: JSONObject, key: String, errorMsg: String): Int {
        val raw = obj.opt(key)
        if (raw is Int) return raw
        if (raw is Long && raw in Int.MIN_VALUE..Int.MAX_VALUE) return raw.toInt()
        throw IllegalArgumentException(errorMsg)
    }

    private fun runden(wert: BigInteger, divisor: BigInteger): BigInteger {
        if (wert < BigInteger.ZERO) return runden(wert.negate(), divisor).negate()
        return (wert + divisor.divide(TWO)).divide(divisor)
    }

    private fun cent(wert: BigInteger): BigInteger = runden(wert, DIVISOR)

    fun kontrollbetragCent(
        auftrag: JSONObject,
        gelieferteMengen: List<Int>,
        neueRueckgaben: List<SoftdrinkRueckgabe>
    ): Int {
        pruefeOriginal(auftrag)
        val id = auftrag.optString("auftrag_id", "")
        val abrechnung = objekt(auftrag.opt("abrechnung"), "Abrechnung")
        val positionen = auftrag.optJSONArray("positionen")
            ?: throw IllegalArgumentException("Auftrag $id: Positionen fehlen.")
        if (gelieferteMengen.size != positionen.length()) {
            throw IllegalArgumentException("Auftrag $id: Anzahl der Mengen stimmt nicht.")
        }

        val satz = wert(abrechnung.opt("pfand_mwst_satz"), 2, "Pfandsteuersatz")
        val nettbrut = abrechnung.opt("nettbrut") == true
        val pfandFaktor = if (nettbrut) BASIS else BASIS + satz

        var warenBrutto = BigInteger.ZERO
        var lieferpfand = BigInteger.ZERO
        var originalWaren = BigInteger.ZERO
        var originalLieferpfand = BigInteger.ZERO

        for (i in 0 until positionen.length()) {
            val pos = objekt(positionen.opt(i), "Position")
            val mengeSoll = intWert(pos, "menge_soll", "Auftrag $id: Ungültige Positionsmenge.")
            val mengeIst = gelieferteMengen[i]
            if (mengeSoll > 100_000 || mengeIst < 0 || mengeIst > mengeSoll) {
                throw IllegalArgumentException("Auftrag $id: Ungültige gelieferte Menge.")
            }

            val menge = BigInteger.valueOf(mengeSoll.toLong())
            val preis = wert(pos.opt("einzelpreis_netto"), 4, "Nettopreis")
            val artikelMwst = wert(pos.opt("mwst_satz"), 2, "Positionssteuersatz")
            val rabatt = wert(pos.opt("rabatt_prozent"), 2, "Rabatt")
            if (rabatt > BASIS || wert(pos.opt("biersteuer"), 4, "Biersteuer") != BigInteger.ZERO) {
                throw IllegalArgumentException("Auftrag $id: Rabatt oder Biersteuer nicht unterstützt.")
            }

            val originalNetto = runden(preis * menge * (BASIS - rabatt), BASIS)
            val originalMwst = runden(originalNetto * artikelMwst, BASIS)
            if (originalNetto != wert(pos.opt("gesamtpreis_netto"), 4, "Nettopositionswert") ||
                originalMwst != wert(pos.opt("waren_mwst_gesamt"), 4, "Positionssteuer") ||
                originalNetto + originalMwst != wert(pos.opt("waren_brutto_gesamt"), 4, "Bruttopositionswert")
            ) {
                throw IllegalArgumentException(
                    "Auftrag $id: Preis, Rabatt und Positionsbeträge stimmen nicht überein."
                )
            }

            val pfand = wert(pos.opt("lieferpfand_gesamt"), 4, "Lieferpfand")
            if (pfand.remainder(menge) != BigInteger.ZERO) {
                throw IllegalArgumentException(
                    "Auftrag $id: Lieferpfand je Einheit ist nicht eindeutig."
                )
            }

            originalWaren += (originalNetto + originalMwst) * BASIS
            originalLieferpfand += pfand * pfandFaktor

            val mengeIstBig = BigInteger.valueOf(mengeIst.toLong())
            val nettoIst = runden(preis * mengeIstBig * (BASIS - rabatt), BASIS)
            warenBrutto += (nettoIst + runden(nettoIst * artikelMwst, BASIS)) * BASIS
            lieferpfand += pfand.divide(menge) * mengeIstBig * pfandFaktor
        }

        val alt = wert(abrechnung.opt("pfand_rueckgabe_original"), 4, "Rückpfand")
        if (cent(originalWaren + originalLieferpfand - alt * pfandFaktor) !=
            wert(abrechnung.opt("original_brutto"), 2, "Belegbetrag")
        ) {
            throw IllegalArgumentException(
                "Auftrag $id: Gerundete Positionsbeträge stimmen nicht mit dem Belegbetrag überein."
            )
        }

        var neu = BigInteger.ZERO
        for (rueckgabe in neueRueckgaben) {
            if (rueckgabe.menge <= 0 ||
                rueckgabe.menge > 100_000 ||
                rueckgabe.einzelpreisCent < 0 ||
                rueckgabe.einzelpreisCent > 999_999_999
            ) {
                throw IllegalArgumentException("Auftrag $id: Ungültige neue Rückgabe.")
            }
            neu += BigInteger.valueOf(rueckgabe.menge.toLong()) *
                BigInteger.valueOf(rueckgabe.einzelpreisCent.toLong()) *
                BigInteger.valueOf(100L)
        }

        val original = warenBrutto + lieferpfand - (alt + neu) * pfandFaktor
        return cent(original).toInt()
    }

    fun pruefeOriginal(auftrag: JSONObject) {
        val id = auftrag.optString("auftrag_id", "")
        val abrechnung = objekt(auftrag.opt("abrechnung"), "Abrechnung")
        val nettbrut = abrechnung.opt("nettbrut")
        val pfandnet = abrechnung.opt("kunde_pfandnet")
        if (abrechnung.opt("pfandberechnung") != true ||
            abrechnung.opt("kunde_mwst") != true ||
            !((nettbrut == false && pfandnet == false) || (nettbrut == true && pfandnet == true))
        ) {
            throw IllegalArgumentException(
                "Auftrag $id: Pfand- oder Steuereinstellung noch nicht unterstützt."
            )
        }
        val satz = wert(abrechnung.opt("pfand_mwst_satz"), 2, "Pfandsteuersatz")
        if (satz > BASIS) {
            throw IllegalArgumentException("Auftrag $id: Ungültiger Pfandsteuersatz.")
        }
        val positionen = auftrag.opt("positionen")
        if (positionen !is JSONArray || positionen.length() == 0) {
            throw IllegalArgumentException("Auftrag $id: Positionen fehlen.")
        }

        var gesamt = BigInteger.ZERO
        var hatAbweichendeSteuersaetze = false
        for (i in 0 until positionen.length()) {
            val pos = objekt(positionen.opt(i), "Position")
            val mengeSoll = intWert(pos, "menge_soll", "Auftrag $id: Ungültige Positionsmenge.")
            if (mengeSoll <= 0) {
                throw IllegalArgumentException("Auftrag $id: Ungültige Positionsmenge.")
            }
            val mwst = wert(pos.opt("mwst_satz"), 2, "Positionssteuersatz")
            if (mwst > BASIS) {
                throw IllegalArgumentException("Auftrag $id: Ungültiger Positionssteuersatz.")
            }
            hatAbweichendeSteuersaetze = hatAbweichendeSteuersaetze || (mwst != satz)
            val netto = wert(pos.opt("gesamtpreis_netto"), 4, "Nettopositionswert")
            val pfand = wert(pos.opt("lieferpfand_gesamt"), 4, "Lieferpfand")
            gesamt += netto * (BASIS + mwst)
            gesamt += pfand * if (nettbrut == true) BASIS else (BASIS + satz)
        }

        if (hatAbweichendeSteuersaetze &&
            wert(abrechnung.opt("erste_rechnungs_mwst"), 2, "erster Rechnungssteuersatz") != satz
        ) {
            throw IllegalArgumentException(
                "Auftrag $id: Pfandsteuersatz bei gemischten Steuersätzen nicht eindeutig."
            )
        }

        val vorhanden = auftrag.opt("leergut_vorhanden")
        if (vorhanden !is JSONArray) {
            throw IllegalArgumentException("Auftrag $id: Vorhandenes Leergut fehlt.")
        }
        var rueckpfand = BigInteger.ZERO
        for (i in 0 until vorhanden.length()) {
            val position = objekt(vorhanden.opt(i), "Vorhandenes Leergut")
            val menge = intWert(position, "menge", "Auftrag $id: Ungültige Leergutmenge.")
            if (menge <= 0) {
                throw IllegalArgumentException("Auftrag $id: Ungültige Leergutmenge.")
            }
            rueckpfand += wert(position.opt("betrag_gesamt"), 4, "Leergutbetrag")
        }
        if (rueckpfand != wert(abrechnung.opt("pfand_rueckgabe_original"), 4, "Rückpfand")) {
            throw IllegalArgumentException(
                "Auftrag $id: Vorhandenes Leergut stimmt nicht mit dem Rückpfand überein."
            )
        }
        gesamt -= rueckpfand * if (nettbrut == true) BASIS else (BASIS + satz)
        if (gesamt < BigInteger.ZERO ||
            cent(gesamt) != wert(abrechnung.opt("original_brutto"), 2, "Belegbetrag")
        ) {
            throw IllegalArgumentException(
                "Auftrag $id: Originalbetrag stimmt mit dem Kontrollbetrag nicht überein."
            )
        }
    }
}
