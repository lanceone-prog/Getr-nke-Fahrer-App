/// Belegerstellung Service für steuerlich korrekte Rechnungskorrektionen
/// und Leergut-Verbuchung in Softdrink2000
/// 
/// **Workflow:**
/// 1. Fahrer macht Rückmeldung (Mengen, Leergut)
/// 2. App berechnet Kontrollbetrag mit BigInt-Präzision
/// 3. FoxPro importiert Rückmeldung JSON + Leergut
/// 4. Admin prüft in Softdrink2000 und erstellt manuell Rechnungskorrektur (Gutschrift)
/// 5. Leergut wird zu Kundenlager verbucht

class Belegerstellung {
  /// Rechnungsnummer (FK zu FAKTURA.RE_NR)
  final String rechnungsnummer;

  /// Fahrernummer und Rückmeldedatum
  final String fahrerNummer;
  final String rueckmeldeDatum;

  /// Mengenänderungen pro Position (Position-Index -> neue Ist-Menge)
  /// Ist-Menge < Soll-Menge = Storno der Differenz
  final Map<int, int> mengenAenderungen;

  /// Neue Leergut-Rückgaben (Gebinde-ID -> Menge)
  final Map<String, int> neueLeergutRueckgaben;

  /// Steuersätze pro Position (für korrekte Rechnungskorrektur)
  final Map<int, double> steuersaetzeProzent;

  /// Markierung: ob Korrektur bereits verbucht wurde
  bool korrektionVerbucht = false;

  Belegerstellung({
    required this.rechnungsnummer,
    required this.fahrerNummer,
    required this.rueckmeldeDatum,
    required this.mengenAenderungen,
    required this.neueLeergutRueckgaben,
    required this.steuersaetzeProzent,
  });

  /// Konvertiere zu JSON für FoxPro-Import
  /// Struktur entspricht dem erwartetem Format in fahrer_ausgabe_import.prg
  Map<String, dynamic> toJson() {
    return {
      'rechnungsnummer': rechnungsnummer,
      'fahrer_nummer': fahrerNummer,
      'rueckmelde_datum': rueckmeldeDatum,
      'mengen_aenderungen': mengenAenderungen,
      'neue_leergut_rueckgaben': neueLeergutRueckgaben,
      'steuersaetze_prozent': steuersaetzeProzent,
      'korrektur_verbucht': korrektionVerbucht,
    };
  }

  /// Validiere, dass Steuersätze und Mengen konsistent sind
  void validate() {
    if (mengenAenderungen.isEmpty && neueLeergutRueckgaben.isEmpty) {
      throw StateError('Belegerstellung: Keine Mengenänderungen oder Leergutänderungen vorhanden.');
    }

    if (rechnungsnummer.isEmpty || fahrerNummer.isEmpty) {
      throw StateError('Belegerstellung: Rechnungsnummer oder Fahrernummer fehlt.');
    }

    // Steuersätze sollten zwischen 0 und 100% liegen
    for (final satz in steuersaetzeProzent.values) {
      if (satz < 0 || satz > 100) {
        throw StateError('Belegerstellung: Ungültiger Steuersatz $satz%.');
      }
    }
  }

  /// Beschreibung für Logging/Audit
  @override
  String toString() {
    final parts = [
      'Belegerstellung($rechnungsnummer)',
      'Fahrer: $fahrerNummer',
      'Datum: $rueckmeldeDatum',
    ];
    if (mengenAenderungen.isNotEmpty) {
      parts.add('Mengenänderungen: ${mengenAenderungen.length} Position(en)');
    }
    if (neueLeergutRueckgaben.isNotEmpty) {
      parts.add('Leergut-Rückgaben: ${neueLeergutRueckgaben.length} Gebinde');
    }
    return parts.join(' | ');
  }
}

/// Für die Leergut-Verbuchung zum Kundenlager
class LeergutVerbuchung {
  final String kundNr;
  final String gebindeId;
  final String gebindeBezeichnung;
  final int menge;
  final double pfandEinzel; // Katalogwert vor Steuer
  final String verbuchungsDatum;
  final String fahrerNummer;

  LeergutVerbuchung({
    required this.kundNr,
    required this.gebindeId,
    required this.gebindeBezeichnung,
    required this.menge,
    required this.pfandEinzel,
    required this.verbuchungsDatum,
    required this.fahrerNummer,
  });

  Map<String, dynamic> toJson() {
    return {
      'kund_nr': kundNr,
      'gebinde_id': gebindeId,
      'gebinde_bezeichnung': gebindeBezeichnung,
      'menge': menge,
      'pfand_einzel': pfandEinzel,
      'verbuchungs_datum': verbuchungsDatum,
      'fahrer_nummer': fahrerNummer,
      'lagerbestand_typ': 'KUNDENLAGER', // Ziel: Kundenlager
    };
  }
}
