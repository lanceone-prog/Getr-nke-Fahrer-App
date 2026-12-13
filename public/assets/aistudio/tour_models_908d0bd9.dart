import '../services/softdrink_abgleich.dart';
import 'pfand_katalog.dart';

enum BelegTyp { rechnung, lieferschein }

enum ZahlungsArt { bar, rechnung, ecKarte, lastschrift }

enum AuftragsStatus { offen, erledigt, nichtAngetroffen }

class Tour {
  final String tourId;
  final String datum;
  final String fahrerNummer;
  final String fahrerName;
  int? kilometerStart;
  bool abfahrtCheckOk;
  List<Auftrag> auftraege;
  final List<PfandArtikel>? softdrinkPfandkatalog;

  Tour({
    required this.tourId,
    required this.datum,
    required this.fahrerNummer,
    required this.fahrerName,
    this.kilometerStart,
    this.abfahrtCheckOk = false,
    required this.auftraege,
    this.softdrinkPfandkatalog,
  });

  /// Berechnet das gesamte zu übergebende Bargeld für den Tagesabschluss
  double get tagesKasseBar {
    return auftraege
        .where((a) =>
            a.status == AuftragsStatus.erledigt &&
            a.belegTyp == BelegTyp.rechnung &&
            a.softdrinkOriginal == null &&
            a.zahlungsArtIst == ZahlungsArt.bar)
        .fold(0.0, (sum, a) => sum + a.endSummeBrutto);
  }

  factory Tour.fromJson(Map<String, dynamic> json) {
    final pfand = json['softdrink_pfandkatalog'];
    return Tour(
      tourId: json['tour_id'] ?? '',
      datum: json['datum'] ?? '',
      fahrerNummer: json['mitarbeiter_nr'] ?? '',
      fahrerName: json['fahrer_name'] ?? '',
      softdrinkPfandkatalog: pfand == null
          ? null
          : (pfand as List<dynamic>)
              .map((item) => PfandArtikel(
                  item['nummer'] as String,
                  item['bezeichnung'] as String,
                  (item['preis'] as num).toDouble()))
              .toList(),
      kilometerStart: json['kilometer_start'],
      abfahrtCheckOk: json['abfahrt_check_ok'] ?? false,
      auftraege: (json['auftraege'] as List<dynamic>? ?? [])
          .map((e) => Auftrag.fromJson(e))
          .toList(),
    );
  }

  Map<String, dynamic> toJson() => {
        'tour_id': tourId,
        'datum': datum,
        'mitarbeiter_nr': fahrerNummer,
        'fahrer_name': fahrerName,
        if (softdrinkPfandkatalog != null)
          'softdrink_pfandkatalog': softdrinkPfandkatalog!
              .map((a) => {
                    'nummer': a.nummer,
                    'bezeichnung': a.bezeichnung,
                    'preis': a.pfand
                  })
              .toList(),
        'kilometer_start': kilometerStart,
        'abfahrt_check_ok': abfahrtCheckOk,
        'tageskasse_bar_soll': double.parse(tagesKasseBar.toStringAsFixed(2)),
        'auftraege': auftraege.map((e) => e.toJson()).toList(),
      };
}

class Auftrag {
  final String auftragId;
  final BelegTyp belegTyp;
  final Kunde kunde;
  final ZahlungsArt zahlungsArtSoll;
  ZahlungsArt zahlungsArtIst;
  AuftragsStatus status;
  int sortIndex;

  List<AuftragsPosition> positionen;
  List<LeergutPosition> leergutRueckgabe;
  List<BruchPosition> bruchUndZugaben;
  final Map<String, dynamic>? softdrinkOriginal;

  String fahrerNotiz;
  bool notizDauerhaftMerken;
  String? unterschriftBase64;
  String? fotoPfad;
  DateTime? abgeschlossenUm;

  Auftrag({
    required this.auftragId,
    required this.belegTyp,
    required this.kunde,
    required this.zahlungsArtSoll,
    ZahlungsArt? zahlungsArtIst,
    this.status = AuftragsStatus.offen,
    this.sortIndex = 0,
    required this.positionen,
    List<LeergutPosition>? leergutRueckgabe,
    List<BruchPosition>? bruchUndZugaben,
    this.softdrinkOriginal,
    this.fahrerNotiz = '',
    this.notizDauerhaftMerken = false,
    this.unterschriftBase64,
    this.fotoPfad,
    this.abgeschlossenUm,
  })  : zahlungsArtIst = zahlungsArtIst ?? zahlungsArtSoll,
        leergutRueckgabe = leergutRueckgabe ?? [],
        bruchUndZugaben = bruchUndZugaben ?? [];

  /// Erzeugt automatisch die Minus-Positionen für alle gekürzten Artikel
  List<AuftragsPosition> get stornoMinusPositionen {
    return positionen.where((p) => p.mengeIst < p.mengeSoll).map((p) {
      final diff = p.mengeIst - p.mengeSoll; // Negativer Wert, z.B. -2
      return AuftragsPosition(
        pos: 999,
        artNr: p.artNr,
        bezeichnung: 'STORNO / FEHLMENGE: ${p.bezeichnung}',
        mengeSoll: diff,
        mengeIst: diff,
        einzelPreisBrutto: p.einzelPreisBrutto,
        pfandEinzel: p.pfandEinzel,
        isAutoMinusPosition: true,
      );
    }).toList();
  }

  /// Kombinierte Positionsliste (Originalpositionen + automatische Minus-Positionen am Ende)
  List<AuftragsPosition> get belegPositionenMitStorno => [
        ...positionen,
        ...stornoMinusPositionen,
      ];

  /// Warenwert inkl. Storno-Abzug (bei Lieferschein immer 0.0)
  double get warenWertGesamt {
    if (belegTyp == BelegTyp.lieferschein) return 0.0;
    return positionen.fold(
        0.0, (sum, p) => sum + (p.mengeIst * p.einzelPreisBrutto));
  }

  /// Lieferpfand für die tatsächlich gelieferten Mengen.
  double get lieferPfandGesamt {
    return positionen.fold(0.0, (sum, p) => sum + (p.mengeIst * p.pfandEinzel));
  }

  /// Gesamtes zurückgenommenes Pfand aus dem Leergut-Modul
  double get rueckPfandGesamt {
    return leergutRueckgabe.fold(
        0.0, (sum, l) => sum + (l.menge * l.pfandEinzel));
  }

  /// Finale Rundsumme / Endsumme
  double get endSummeBrutto {
    if (belegTyp == BelegTyp.lieferschein) return 0.0;
    if (softdrinkOriginal != null) {
      return SoftdrinkAbgleich.kontrollbetragCent(
            softdrinkOriginal!,
            gelieferteMengen: positionen.map((p) => p.mengeIst).toList(),
            neueRueckgaben: leergutRueckgabe
                .map((l) => SoftdrinkRueckgabe(
                    menge: l.menge,
                    einzelpreisCent: (l.pfandEinzel * 100).round()))
                .toList(),
          ) /
          100;
    }
    return warenWertGesamt + lieferPfandGesamt - rueckPfandGesamt;
  }

  /// Plausibilitätsprüfung: Wurde Ware geliefert, aber kein Leergut erfasst?
  bool get warnungKeinLeergut {
    final gelieferteMenge = positionen.fold(0, (sum, p) => sum + p.mengeIst);
    final leergutMenge = leergutRueckgabe.fold(0, (sum, l) => sum + l.menge);
    return gelieferteMenge > 0 && leergutMenge == 0;
  }

  factory Auftrag.fromJson(Map<String, dynamic> json) {
    return Auftrag(
      auftragId: json['auftrag_id'] ?? '',
      softdrinkOriginal: json['softdrink_original'] as Map<String, dynamic>?,
      belegTyp: (json['beleg_typ']?.toString().toUpperCase() == 'LIEFERSCHEIN')
          ? BelegTyp.lieferschein
          : BelegTyp.rechnung,
      kunde: Kunde.fromJson(json['kunde'] ?? {}),
      zahlungsArtSoll: _parseZahlungsArt(json['zahlungsart_soll']),
      zahlungsArtIst: json['zahlungsart_ist'] != null
          ? _parseZahlungsArt(json['zahlungsart_ist'])
          : null,
      status: _parseStatus(json['status']),
      sortIndex: json['sort_index'] ?? 0,
      positionen:
          ((json['positionen'] ?? json['positionen_final']) as List<dynamic>? ??
                  [])
              .where((e) => e['is_storno_position'] != true)
              .map((e) => AuftragsPosition.fromJson(e))
              .toList(),
      leergutRueckgabe: (json['leergut_rueckgabe'] as List<dynamic>? ?? [])
          .map((e) => LeergutPosition.fromJson(e))
          .toList(),
      bruchUndZugaben: (json['bruch_und_zugaben'] as List<dynamic>? ?? [])
          .map((e) => BruchPosition.fromJson(e))
          .toList(),
      fahrerNotiz: json['fahrer_notiz'] ?? '',
      notizDauerhaftMerken: json['notiz_dauerhaft_merken'] ?? false,
      unterschriftBase64: json['unterschrift_base64'],
      fotoPfad: json['foto_pfad'],
      abgeschlossenUm: json['abgeschlossen_um'] == null
          ? null
          : DateTime.parse(json['abgeschlossen_um']),
    );
  }

  Map<String, dynamic> toJson() => {
        'auftrag_id': auftragId,
        if (softdrinkOriginal != null) 'softdrink_original': softdrinkOriginal,
        'beleg_typ': belegTyp.name.toUpperCase(),
        'zahlungsart_soll': zahlungsArtSoll.name.toUpperCase(),
        'zahlungsart_ist': zahlungsArtIst.name.toUpperCase(),
        'status': status.name.toUpperCase(),
        'sort_index': sortIndex,
        'kunde': kunde.toJson(),
        'positionen': positionen.map((e) => e.toJson()).toList(),
        'positionen_final':
            belegPositionenMitStorno.map((e) => e.toJson()).toList(),
        'leergut_rueckgabe': leergutRueckgabe.map((e) => e.toJson()).toList(),
        'bruch_und_zugaben': bruchUndZugaben.map((e) => e.toJson()).toList(),
        'endsumme_brutto': double.parse(endSummeBrutto.toStringAsFixed(2)),
        'fahrer_notiz': fahrerNotiz,
        'notiz_dauerhaft_merken': notizDauerhaftMerken,
        'unterschrift_base64': unterschriftBase64,
        'foto_pfad': fotoPfad,
        'abgeschlossen_um': abgeschlossenUm?.toIso8601String(),
      };

  static ZahlungsArt _parseZahlungsArt(dynamic val) {
    switch (val?.toString().trim().toUpperCase()) {
      case 'BAR':
      case 'NUR GEGEN BAR':
        return ZahlungsArt.bar;
      case 'EC_KARTE':
      case 'ECKARTE':
      case 'EC-KARTE':
      case 'ECC-KARTE':
        return ZahlungsArt.ecKarte;
      case 'LASTSCHRIFT':
      case 'BANKEINZUG':
        return ZahlungsArt.lastschrift;
      case 'ÜBERWEISUNG':
      case 'UEBERWEISUNG':
      case 'RECHNUNG':
        return ZahlungsArt.rechnung;
      default:
        return ZahlungsArt.rechnung;
    }
  }

  static AuftragsStatus _parseStatus(dynamic value) {
    switch (value?.toString().toUpperCase()) {
      case 'ERLEDIGT':
        return AuftragsStatus.erledigt;
      case 'NICHTANGETROFFEN':
      case 'NICHT_ANGETROFFEN':
        return AuftragsStatus.nichtAngetroffen;
      default:
        return AuftragsStatus.offen;
    }
  }
}

class Kunde {
  final String kdNr;
  final String name;
  final String strasse;
  final String plz;
  final String ort;
  final String telefon;
  final String bemerkung;

  Kunde({
    required this.kdNr,
    required this.name,
    required this.strasse,
    required this.plz,
    required this.ort,
    this.telefon = '',
    this.bemerkung = '',
  });

  String get vollstaendigeAdresse => '$strasse, $plz $ort';

  factory Kunde.fromJson(Map<String, dynamic> json) => Kunde(
        kdNr: json['kdnr'] ?? '',
        name: json['name'] ?? '',
        strasse: json['strasse'] ?? '',
        plz: json['plz'] ?? '',
        ort: json['ort'] ?? '',
        telefon: json['telefon'] ?? '',
        bemerkung: json['bemerkung'] ?? '',
      );

  Map<String, dynamic> toJson() => {
        'kdnr': kdNr,
        'name': name,
        'strasse': strasse,
        'plz': plz,
        'ort': ort,
        'telefon': telefon,
        'bemerkung': bemerkung,
      };
}

class AuftragsPosition {
  final int pos;
  final String artNr;
  final String bezeichnung;
  final int mengeSoll;
  int mengeIst;
  final double einzelPreisBrutto;
  final double pfandEinzel;
  final double steuersatz;
  final bool isAutoMinusPosition;

  AuftragsPosition({
    required this.pos,
    required this.artNr,
    required this.bezeichnung,
    required this.mengeSoll,
    int? mengeIst,
    required this.einzelPreisBrutto,
    required this.pfandEinzel,
    this.steuersatz = 19.0,
    this.isAutoMinusPosition = false,
  }) : mengeIst = mengeIst ?? mengeSoll;

  factory AuftragsPosition.fromJson(Map<String, dynamic> json) =>
      AuftragsPosition(
        pos: json['pos'] ?? 0,
        artNr: json['artnr'] ?? '',
        bezeichnung: json['bezeichnung'] ?? '',
        mengeSoll: json['menge_soll'] ?? 0,
        mengeIst: json['menge_ist'],
        einzelPreisBrutto: (json['einzelpreis_brutto'] ?? 0).toDouble(),
        pfandEinzel: (json['pfand_einzel'] ?? 0).toDouble(),
        steuersatz: (json['steuersatz'] ?? 19.0).toDouble(),
      );

  Map<String, dynamic> toJson() => {
        'pos': pos,
        'artnr': artNr,
        'bezeichnung': bezeichnung,
        'menge_soll': mengeSoll,
        'menge_ist': mengeIst,
        'einzelpreis_brutto': einzelPreisBrutto,
        'pfand_einzel': pfandEinzel,
        'steuersatz': steuersatz,
        'is_storno_position': isAutoMinusPosition,
      };
}

class LeergutPosition {
  final String gebindeId;
  final String bezeichnung;
  int menge;
  final double pfandEinzel;

  LeergutPosition({
    required this.gebindeId,
    required this.bezeichnung,
    required this.menge,
    required this.pfandEinzel,
  });

  factory LeergutPosition.fromJson(Map<String, dynamic> json) =>
      LeergutPosition(
        gebindeId: json['gebinde_id'] as String,
        bezeichnung: json['bezeichnung'] as String,
        menge: json['menge'] as int,
        pfandEinzel: (json['pfand_einzel'] as num).toDouble(),
      );

  Map<String, dynamic> toJson() => {
        'gebinde_id': gebindeId,
        'bezeichnung': bezeichnung,
        'menge': menge,
        'pfand_einzel': pfandEinzel,
        'pfand_gesamt': double.parse((menge * pfandEinzel).toStringAsFixed(2)),
      };
}

class BruchPosition {
  final String artNr;
  final String bezeichnung;
  final int menge;
  final String typ; // 'BRUCH' oder 'ZUGABE'

  BruchPosition({
    required this.artNr,
    required this.bezeichnung,
    required this.menge,
    required this.typ,
  });
  factory BruchPosition.fromJson(Map<String, dynamic> json) => BruchPosition(
        artNr: json['artnr'] as String,
        bezeichnung: json['bezeichnung'] as String,
        menge: json['menge'] as int,
        typ: json['typ'] as String,
      );
  Map<String, dynamic> toJson() => {
        'artnr': artNr,
        'bezeichnung': bezeichnung,
        'menge': menge,
        'typ': typ,
      };
}
