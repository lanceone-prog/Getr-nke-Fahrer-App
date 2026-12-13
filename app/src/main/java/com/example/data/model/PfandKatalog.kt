package com.example.data.model

import java.util.Locale

data class PfandArtikel(
    val nummer: String,
    val bezeichnung: String,
    val pfand: Double
) {
    val cent: Int
        get() = kotlin.math.round(pfand * 100.0).toInt()
}

fun formatEuro(value: Double): String =
    String.format(Locale.GERMANY, "%.2f €", value)

fun formatEuroPlain(value: Double): String =
    String.format(Locale.US, "%.2f", value)

// Standardstamm aus der Leergut-App; offline lokal gespeichert.
val StandardPfandKatalog: List<PfandArtikel> = listOf(
    PfandArtikel("9006", "6 x 0,05 € + 1,50 € (Flaschenkiste 6er)", 1.80),
    PfandArtikel("9010", "10 x 0,08 € + 1,50 € (Flaschenkiste 10er)", 2.30),
    PfandArtikel("9011", "11 x 0,08 € + 1,50 € (Half-Crate Bier 0,5l)", 2.38),
    PfandArtikel("9012", "12 x 0,05 € + 1,50 € (Flaschenkiste 12er)", 2.10),
    PfandArtikel("9020", "20 x 0,08 € + 1,50 € (Kasten Bier 0,5l)", 3.10),
    PfandArtikel("9024", "24 x 0,08 € + 1,50 € (Kasten Bier 0,33l)", 3.42),
    PfandArtikel("9027", "27 x 0,08 € + 1,50 € (Flaschenkiste 27er)", 3.66),
    PfandArtikel("9028", "28 x 0,08 € + 1,50 € (Flaschenkiste 28er)", 3.74),
    PfandArtikel("9112", "12 x 0,08 € + 1,50 € (Half-Crate Bier 0,33l)", 2.46),
    PfandArtikel("9324", "24 x 0,10 + 1,50", 3.90),
    PfandArtikel("9330", "30 x 0,10 + 1,50", 4.50),
    PfandArtikel("9406", "6 x 0,15 + 1,50", 2.40),
    PfandArtikel("9408", "8 x 0,15 + 1,50", 2.70),
    PfandArtikel("9409", "9 x 0,15 + 1,50", 2.85),
    PfandArtikel("9410", "10 x 0,15 + 1,50", 3.00),
    PfandArtikel("9412", "12 x 0,15 + 1,50", 3.30),
    PfandArtikel("9413", "12 x 0,15 + 3,00", 4.80),
    PfandArtikel("9414", "14 x 0,15 + 1,50", 3.60),
    PfandArtikel("9415", "15 x 0,15 + 1,50", 3.75),
    PfandArtikel("9416", "16 x 0,15 + 1,50", 3.90),
    PfandArtikel("9420", "20 x 0,15 + 1,50", 4.50),
    PfandArtikel("9424", "24 x 0,15 + 1,50", 5.10),
    PfandArtikel("9512", "12 x 0,35 + 1,50", 5.70),
    PfandArtikel("9606", "6 x 0,25 + 1,50", 3.00),
    PfandArtikel("9609", "9 x 0,25 + 1,50", 3.75),
    PfandArtikel("9613", "12 x 0,25 + 1,50", 4.50),
    PfandArtikel("9620", "20 x 0,25 + 1,50", 6.50),
    PfandArtikel("9624", "Dose/Fl. 24 x 0,25", 6.00),
    PfandArtikel("9625", "2 x 0,50 + 1,50", 2.50),
    PfandArtikel("9626", "24 x 0,25 + 1,50", 7.50),
    PfandArtikel("9700", "Fass mit Pfand 30,00", 30.00),
    PfandArtikel("9720", "Fass mit Pfand 50,00", 50.00),
    PfandArtikel("9723", "Weinfass mit Pfand 72,00", 72.00),
    PfandArtikel("9730", "Premix mit Pfand 10,-", 10.00),
    PfandArtikel("9740", "Leerkiste 1,50", 1.50),
    PfandArtikel("9741", "Leerkiste 3,00", 3.00),
    PfandArtikel("9750", "Palette m. Pfand", 7.50),
    PfandArtikel("9789", "Rollwagen m. Pfand", 80.00),
    PfandArtikel("LG-EINZEL", "Einzelflasche Mehrweg", 0.08)
)
