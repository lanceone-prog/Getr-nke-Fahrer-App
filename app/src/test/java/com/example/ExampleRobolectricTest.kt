package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.service.PfandImportService
import com.example.domain.SoftdrinkAbgleich
import com.example.domain.SoftdrinkRueckgabe
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Getränke-Zustellung", appName)
    }

    @Test
    fun `softdrink abgleich calculates exact control amount with return empties`() {
        val auftrag = JSONObject().apply {
            put("auftrag_id", "SD-1001")
            put("abrechnung", JSONObject().apply {
                put("pfandberechnung", true)
                put("kunde_mwst", true)
                put("nettbrut", false)
                put("kunde_pfandnet", false)
                put("pfand_mwst_satz", 19.0)
                put("erste_rechnungs_mwst", 19.0)
                put("pfand_rueckgabe_original", 0.0)
                // 2 x 10.00 netto + 19% = 23.80; 2 x 3.00 pfand + 19% = 7.14 -> 30.94
                put("original_brutto", 30.94)
            })
            put("positionen", JSONArray().apply {
                put(JSONObject().apply {
                    put("menge_soll", 2)
                    put("einzelpreis_netto", 10.0)
                    put("mwst_satz", 19.0)
                    put("rabatt_prozent", 0.0)
                    put("biersteuer", 0.0)
                    put("gesamtpreis_netto", 20.0)
                    put("waren_mwst_gesamt", 3.8)
                    put("waren_brutto_gesamt", 23.8)
                    put("lieferpfand_gesamt", 6.0)
                })
            })
            put("leergut_vorhanden", JSONArray())
        }

        val fullCent = SoftdrinkAbgleich.kontrollbetragCent(
            auftrag = auftrag,
            gelieferteMengen = listOf(2),
            neueRueckgaben = emptyList()
        )
        assertEquals(3094, fullCent)

        // 1x return crate 3.00 + 19% = 3.57 -> 30.94 - 3.57 = 27.37
        val withReturn = SoftdrinkAbgleich.kontrollbetragCent(
            auftrag = auftrag,
            gelieferteMengen = listOf(2),
            neueRueckgaben = listOf(SoftdrinkRueckgabe(menge = 1, einzelpreisCent = 300))
        )
        assertEquals(2737, withReturn)
    }

    @Test
    fun `pfand import parses softdrink2000_pfand_v1 catalog`() {
        val json = """
            {
              "format": "softdrink2000_pfand_v1",
              "artikel": [
                {"nummer": "9020", "bezeichnung": "Kasten Bier 0,5l", "preis": 3.10}
              ]
            }
        """.trimIndent()
        val parsed = PfandImportService.parse(json)
        assertEquals(1, parsed.size)
        assertEquals("9020", parsed.first().nummer)
        assertEquals(310, parsed.first().cent)
    }
}
