class SoftdrinkRueckgabe {
  final int menge;
  final int einzelpreisCent;

  const SoftdrinkRueckgabe({
    required this.menge,
    required this.einzelpreisCent,
  });
}

class SoftdrinkAbgleich {
  static BigInt _wert(dynamic value, int stellen, String feld) {
    if (value is! num || !value.isFinite || value < 0) {
      throw FormatException('Ungültiger Wert für $feld.');
    }
    final text = value.toString();
    final match = RegExp(r'^(\d+)(?:\.(\d+))?$').firstMatch(text);
    if (match == null || match.group(1)!.length > 9) {
      throw FormatException('Ungültiger Wert für $feld.');
    }
    final nachkomma = match.group(2) ?? '';
    if (nachkomma.length > stellen) {
      throw FormatException('Zu viele Nachkommastellen für $feld.');
    }
    return BigInt.parse(match.group(1)! + nachkomma.padRight(stellen, '0'));
  }

  static Map<String, dynamic> _objekt(dynamic value, String feld) {
    if (value is! Map<String, dynamic>) {
      throw FormatException('$feld fehlt oder ist ungültig.');
    }
    return value;
  }

  static BigInt _cent(BigInt wert) {
    final divisor = BigInt.from(1000000);
    return _runden(wert, divisor);
  }

  static BigInt _runden(BigInt wert, BigInt divisor) {
    if (wert.isNegative) return -_runden(-wert, divisor);
    return (wert + divisor ~/ BigInt.two) ~/ divisor;
  }

  /// Berechnet einen Kontrollbetrag in Cent, aber erzeugt keinen Steuerbeleg.
  static int kontrollbetragCent(
    Map<String, dynamic> auftrag, {
    required List<int> gelieferteMengen,
    required List<SoftdrinkRueckgabe> neueRueckgaben,
  }) {
    pruefeOriginal(auftrag);
    final id = auftrag['auftrag_id'];
    final abrechnung = _objekt(auftrag['abrechnung'], 'Abrechnung');
    final positionen = auftrag['positionen'] as List;
    if (gelieferteMengen.length != positionen.length) {
      throw FormatException('Auftrag $id: Anzahl der Mengen stimmt nicht.');
    }
    final basis = BigInt.from(10000);
    final satz = _wert(abrechnung['pfand_mwst_satz'], 2, 'Pfandsteuersatz');
    final pfandFaktor = abrechnung['nettbrut'] == true ? basis : basis + satz;
    var warenBrutto = BigInt.zero;
    var lieferpfand = BigInt.zero;
    var originalWaren = BigInt.zero;
    var originalLieferpfand = BigInt.zero;
    for (var i = 0; i < positionen.length; i++) {
      final pos = _objekt(positionen[i], 'Position');
      final mengeSoll = pos['menge_soll'] as int;
      final mengeIst = gelieferteMengen[i];
      if (mengeSoll > 100000 || mengeIst < 0 || mengeIst > mengeSoll) {
        throw FormatException('Auftrag $id: Ungültige gelieferte Menge.');
      }
      final menge = BigInt.from(mengeSoll);
      final preis = _wert(pos['einzelpreis_netto'], 4, 'Nettopreis');
      final artikelMwst = _wert(pos['mwst_satz'], 2, 'Positionssteuersatz');
      final rabatt = _wert(pos['rabatt_prozent'], 2, 'Rabatt');
      if (rabatt > basis ||
          _wert(pos['biersteuer'], 4, 'Biersteuer') != BigInt.zero) {
        throw FormatException(
            'Auftrag $id: Rabatt oder Biersteuer nicht unterstützt.');
      }
      final originalNetto = _runden(preis * menge * (basis - rabatt), basis);
      final originalMwst = _runden(originalNetto * artikelMwst, basis);
      if (originalNetto !=
              _wert(pos['gesamtpreis_netto'], 4, 'Nettopositionswert') ||
          originalMwst !=
              _wert(pos['waren_mwst_gesamt'], 4, 'Positionssteuer') ||
          originalNetto + originalMwst !=
              _wert(pos['waren_brutto_gesamt'], 4, 'Bruttopositionswert')) {
        throw FormatException(
            'Auftrag $id: Preis, Rabatt und Positionsbeträge stimmen nicht überein.');
      }
      final pfand = _wert(pos['lieferpfand_gesamt'], 4, 'Lieferpfand');
      if (pfand % menge != BigInt.zero) {
        throw FormatException(
            'Auftrag $id: Lieferpfand je Einheit ist nicht eindeutig.');
      }
      originalWaren += (originalNetto + originalMwst) * basis;
      originalLieferpfand += pfand * pfandFaktor;
      final nettoIst =
          _runden(preis * BigInt.from(mengeIst) * (basis - rabatt), basis);
      warenBrutto +=
          (nettoIst + _runden(nettoIst * artikelMwst, basis)) * basis;
      lieferpfand += pfand ~/ menge * BigInt.from(mengeIst) * pfandFaktor;
    }
    final alt = _wert(abrechnung['pfand_rueckgabe_original'], 4, 'Rückpfand');
    if (_cent(originalWaren + originalLieferpfand - alt * pfandFaktor) !=
        _wert(abrechnung['original_brutto'], 2, 'Belegbetrag')) {
      throw FormatException(
          'Auftrag $id: Gerundete Positionsbeträge stimmen nicht mit dem Belegbetrag überein.');
    }
    var neu = BigInt.zero;
    for (final rueckgabe in neueRueckgaben) {
      if (rueckgabe.menge <= 0 ||
          rueckgabe.menge > 100000 ||
          rueckgabe.einzelpreisCent < 0 ||
          rueckgabe.einzelpreisCent > 999999999) {
        throw FormatException('Auftrag $id: Ungültige neue Rückgabe.');
      }
      neu += BigInt.from(rueckgabe.menge) *
          BigInt.from(rueckgabe.einzelpreisCent) *
          BigInt.from(100);
    }
    final original = warenBrutto + lieferpfand - (alt + neu) * pfandFaktor;
    return _cent(original).toInt();
  }

  /// Prüft den unveränderten Originalzustand; ist keine Abrechnung.
  static void pruefeOriginal(Map<String, dynamic> auftrag) {
    final id = auftrag['auftrag_id'];
    final abrechnung = _objekt(auftrag['abrechnung'], 'Abrechnung');
    final nettbrut = abrechnung['nettbrut'];
    final pfandnet = abrechnung['kunde_pfandnet'];
    if (abrechnung['pfandberechnung'] != true ||
        abrechnung['kunde_mwst'] != true ||
        !((nettbrut == false && pfandnet == false) ||
            (nettbrut == true && pfandnet == true))) {
      throw FormatException(
          'Auftrag $id: Pfand- oder Steuereinstellung noch nicht unterstützt.');
    }
    final satz = _wert(abrechnung['pfand_mwst_satz'], 2, 'Pfandsteuersatz');
    if (satz > BigInt.from(10000)) {
      throw FormatException('Auftrag $id: Ungültiger Pfandsteuersatz.');
    }
    final positionen = auftrag['positionen'];
    if (positionen is! List || positionen.isEmpty) {
      throw FormatException('Auftrag $id: Positionen fehlen.');
    }
    final basis = BigInt.from(10000);
    var gesamt = BigInt.zero;
    var hatAbweichendeSteuersaetze = false;
    for (final item in positionen) {
      final pos = _objekt(item, 'Position');
      if (pos['menge_soll'] is! int || (pos['menge_soll'] as int) <= 0) {
        throw FormatException('Auftrag $id: Ungültige Positionsmenge.');
      }
      final mwst = _wert(pos['mwst_satz'], 2, 'Positionssteuersatz');
      if (mwst > basis) {
        throw FormatException('Auftrag $id: Ungültiger Positionssteuersatz.');
      }
      hatAbweichendeSteuersaetze |= mwst != satz;
      final netto = _wert(pos['gesamtpreis_netto'], 4, 'Nettopositionswert');
      final pfand = _wert(pos['lieferpfand_gesamt'], 4, 'Lieferpfand');
      gesamt += netto * (basis + mwst);
      gesamt += pfand * (nettbrut == true ? basis : basis + satz);
    }
    if (hatAbweichendeSteuersaetze &&
        _wert(abrechnung['erste_rechnungs_mwst'], 2,
                'erster Rechnungssteuersatz') !=
            satz) {
      throw FormatException(
          'Auftrag $id: Pfandsteuersatz bei gemischten Steuersätzen nicht eindeutig.');
    }
    final vorhanden = auftrag['leergut_vorhanden'];
    if (vorhanden is! List) {
      throw FormatException('Auftrag $id: Vorhandenes Leergut fehlt.');
    }
    var rueckpfand = BigInt.zero;
    for (final item in vorhanden) {
      final position = _objekt(item, 'Vorhandenes Leergut');
      if (position['menge'] is! int || (position['menge'] as int) <= 0) {
        throw FormatException('Auftrag $id: Ungültige Leergutmenge.');
      }
      rueckpfand += _wert(position['betrag_gesamt'], 4, 'Leergutbetrag');
    }
    if (rueckpfand !=
        _wert(abrechnung['pfand_rueckgabe_original'], 4, 'Rückpfand')) {
      throw FormatException(
          'Auftrag $id: Vorhandenes Leergut stimmt nicht mit dem Rückpfand überein.');
    }
    gesamt -= rueckpfand * (nettbrut == true ? basis : basis + satz);
    if (gesamt < BigInt.zero ||
        _cent(gesamt) !=
            _wert(abrechnung['original_brutto'], 2, 'Belegbetrag')) {
      throw FormatException(
          'Auftrag $id: Originalbetrag stimmt mit dem Kontrollbetrag nicht überein.');
    }
  }
}
