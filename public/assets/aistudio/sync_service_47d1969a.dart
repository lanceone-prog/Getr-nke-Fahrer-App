import 'dart:convert';
import 'dart:io';
import 'package:dio/dio.dart';
import 'package:file_picker/file_picker.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';
import '../models/tour_models.dart';
import 'softdrink_abgleich.dart';
import 'pfand_import_service.dart';

class SyncService {
  final Dio _dio = Dio(BaseOptions(
    connectTimeout: const Duration(seconds: 8),
    receiveTimeout: const Duration(seconds: 10),
  ));

  /// Hier eure echte Server-URL der Warenwirtschaft eintragen
  final String apiBaseUrl = 'https://eure-warenwirtschaft.de';

  /// 1. Tour per Fahrernummer über WLAN/Netz abrufen
  Future<Tour> fetchTourForDriver(String fahrerNummer) async {
    // Für direkte Tests in VS Code: Wenn Fahrernummer "999" eingegeben wird,
    // laden wir sofort eine realistische Test-Tour ohne Serververbindung.
    if (fahrerNummer == '999') {
      await Future.delayed(const Duration(milliseconds: 500));
      return _getDemoTour(fahrerNummer);
    }

    final heute = DateTime.now().toIso8601String().split('T').first;
    final response = await _dio.get(
      '$apiBaseUrl/touren',
      queryParameters: {
        'mitarbeiter_nr': fahrerNummer,
        'datum': heute,
      },
    );

    return parseTourForImport(jsonEncode(response.data));
  }

  /// 2. Freier Datei-Import (JSON vom Tablet / USB-Stick / Cloud)
  Future<Tour?> importTourFromFile() async {
    final result = await FilePicker.platform.pickFiles(
      type: FileType.custom,
      allowedExtensions: ['json'],
    );

    if (result != null && result.files.single.path != null) {
      final file = File(result.files.single.path!);
      final content = await file.readAsString();
      return parseTourForImport(content);
    }
    return null;
  }

  Tour parseTourForImport(String content) {
    final dynamic decoded;
    try {
      decoded = jsonDecode(content);
    } on FormatException {
      throw const FormatException(
          'Die Datei ist kein gültiges JSON. Zahlen müssen einen Dezimalpunkt verwenden.');
    }
    if (decoded is! Map<String, dynamic> ||
        decoded['mitarbeiter_nr'] is! String ||
        (decoded['mitarbeiter_nr'] as String).trim().isEmpty ||
        decoded['auftraege'] is! List) {
      throw const FormatException(
          'Tour oder Mitarbeiternummer fehlen in der Importdatei.');
    }
    final orders = decoded['auftraege'] as List;
    if (decoded['format'] == 'softdrink2000_v2') {
      if (decoded['tour_id'] is! String ||
          (decoded['tour_id'] as String).trim().isEmpty ||
          decoded['datum'] is! String ||
          decoded['fahrer_name'] is! String ||
          orders.isEmpty) {
        throw const FormatException(
            'Tourkopf oder Aufträge sind unvollständig.');
      }
      final katalog = PfandImportService().parse(jsonEncode({
        'format': 'softdrink2000_pfand_v1',
        'artikel': decoded['pfand_artikel'],
      }));
      final ids = <String>{};
      final auftraege = <Map<String, dynamic>>[];
      for (final raw in orders) {
        if (raw is! Map<String, dynamic> ||
            raw['auftrag_id'] is! String ||
            (raw['auftrag_id'] as String).trim().isEmpty ||
            !ids.add(raw['auftrag_id'] as String) ||
            raw['re_nr'] is! int ||
            (raw['re_nr'] as int) == 0 ||
            (raw['beleg_typ'] != 'RECHNUNG' && raw['beleg_typ'] != 'LIEFERSCHEIN') ||
            raw['kunde'] is! Map<String, dynamic> ||
            raw['positionen'] is! List ||
            raw['leergut_vorhanden'] is! List ||
            raw.containsKey('leergut_rueckgabe') ||
            raw.containsKey('status')) {
          throw const FormatException(
              'Ungültiger oder nicht unterstützter Softdrink-Auftrag.');
        }
        
        // Lieferscheine müssen mindestens Leergut oder Positionen haben
        final belegTyp = raw['beleg_typ'] as String;
        if (belegTyp == 'LIEFERSCHEIN') {
          final hatPositionen = (raw['positionen'] as List).isNotEmpty;
          final hatLeergut = (raw['leergut_vorhanden'] as List).isNotEmpty;
          if (!hatPositionen && !hatLeergut) {
            throw FormatException(
                'Auftrag ${raw['auftrag_id']}: Lieferschein muss Positionen oder Leergut enthalten.');
          }
        }
        final kunde = raw['kunde'] as Map<String, dynamic>;
        for (final feld in ['kdnr', 'name', 'strasse', 'plz', 'ort']) {
          if (kunde[feld] is! String ||
              (kunde[feld] as String).trim().isEmpty) {
            throw FormatException(
                'Auftrag ${raw['auftrag_id']}: Kunde $feld fehlt.');
          }
        }
        for (final feld in ['telefon', 'bemerkung']) {
          if (kunde[feld] is! String) {
            throw FormatException(
                'Auftrag ${raw['auftrag_id']}: Kunde $feld fehlt.');
          }
        }
        if (raw['zahlungsart_soll'] is! String) {
          throw FormatException(
              'Auftrag ${raw['auftrag_id']}: Zahlungsart fehlt oder ungültiger Typ.');
        }
        
        // Normalisiere UTF-8 Umlaute (Softdrink2000-Export kann garbled sein)
        String normalizeString(String s) {
          s = s
              .replaceAll('ÃœBERWEISUNG', 'UEBERWEISUNG')
              .replaceAll('Ü', 'UE')
              .replaceAll('ü', 'ue')
              .replaceAll('Ö', 'OE')
              .replaceAll('ö', 'oe')
              .replaceAll('Ä', 'AE')
              .replaceAll('ä', 'ae')
              .replaceAll('ß', 'ss');
          return s.trim().toUpperCase();
        }
        
        final zahlungsArtNorm = normalizeString(raw['zahlungsart_soll'] as String);
        if (!const {
          'BAR',
          'NUR GEGEN BAR',
          'RECHNUNG',
          'UEBERWEISUNG',
          'EC_KARTE',
          'ECKARTE',
          'EC-KARTE',
          'ECC-KARTE',
          'LASTSCHRIFT',
          'BANKEINZUG'
        }.contains(zahlungsArtNorm)) {
          throw FormatException(
              'Auftrag ${raw['auftrag_id']}: Unbekannte Zahlungsart: ${raw['zahlungsart_soll']}.');
        }
        // Speichere die normalisierte Version zurück
        raw['zahlungsart_soll'] = zahlungsArtNorm;
        final mengen = <int>[];
        final positionsnummern = <int>{};
        for (final pos in raw['positionen'] as List) {
          if (pos is! Map<String, dynamic> ||
              pos['pos'] is! int ||
              (pos['pos'] as int) <= 0 ||
              !positionsnummern.add(pos['pos'] as int) ||
              pos['artnr'] is! String ||
              (pos['artnr'] as String).trim().isEmpty ||
              pos['bezeichnung'] is! String ||
              (pos['bezeichnung'] as String).trim().isEmpty ||
              pos['menge_soll'] is! int ||
              pos.containsKey('menge_ist')) {
            throw FormatException(
                'Auftrag ${raw['auftrag_id']}: Ungültige Position.');
          }
          
          // Für Rechnungen: Preisfelder erforderlich
          if (belegTyp == 'RECHNUNG') {
            if (pos['einzelpreis_brutto'] is! num ||
                pos['pfand_einzel'] is! num) {
              throw FormatException(
                  'Auftrag ${raw['auftrag_id']}: Position braucht Preise (Rechnung).');
            }
          } else {
            // Für Lieferscheine: Preisfelder optional (können 0 sein)
            if (pos['einzelpreis_brutto'] is! num) {
              pos['einzelpreis_brutto'] = 0.0;
            }
            if (pos['pfand_einzel'] is! num) {
              pos['pfand_einzel'] = 0.0;
            }
          }
          mengen.add(pos['menge_soll'] as int);
        }
        for (final item in raw['leergut_vorhanden'] as List) {
          if (item is! Map<String, dynamic> ||
              item['gebinde_id'] is! String ||
              item['bezeichnung'] is! String) {
            throw FormatException(
                'Auftrag ${raw['auftrag_id']}: Ungültiges vorhandenes Leergut.');
          }
        }
        
        // Nur für Rechnungen: Softdrink-Abgleich
        if (belegTyp == 'RECHNUNG') {
          SoftdrinkAbgleich.kontrollbetragCent(raw,
              gelieferteMengen: mengen, neueRueckgaben: []);
        }
        auftraege.add({...raw, 'softdrink_original': raw});
      }
      return Tour.fromJson({
        ...decoded,
        'auftraege': auftraege,
        'softdrink_pfandkatalog': katalog
            .map((item) => {
                  'nummer': item.nummer,
                  'bezeichnung': item.bezeichnung,
                  'preis': item.pfand
                })
            .toList(),
      });
    }
    if ((decoded['format'] is String &&
            (decoded['format'] as String).startsWith('softdrink2000_')) ||
        orders.any((order) =>
            order is Map<String, dynamic> &&
            order.containsKey('softdrink_original'))) {
      if (decoded['format'] != 'softdrink2000_v1') {
        throw const FormatException(
            'Diese Softdrink-Datei ist keine unterstützte neue Tour.');
      }
    }
    var hatSoftdrinkBelege = false;
    for (final order in orders) {
      if (order is! Map<String, dynamic>) {
        throw const FormatException('Ungültiger Auftrag in der Importdatei.');
      }
      if (order.containsKey('re_nr')) {
        hatSoftdrinkBelege = true;
        if (decoded['format'] == 'softdrink2000_v1') {
          SoftdrinkAbgleich.pruefeOriginal(order);
        }
      }
    }
    if (hatSoftdrinkBelege || decoded['format'] == 'softdrink2000_v1') {
      throw const FormatException(
          'Softdrink2000-Belege können noch nicht sicher abgerechnet werden. '
          'Die Verarbeitung von Mengenänderungen und neuen Rückgaben ist noch nicht freigegeben.');
    }
    return Tour.fromJson(decoded);
  }

  /// 3. Hintergrund-Sync eines einzelnen abgeschlossenen Auftrags
  Future<bool> syncSingleOrder(String tourId, Auftrag auftrag) async {
    try {
      await _dio.post(
        '$apiBaseUrl/touren/$tourId/auftraege/${auftrag.auftragId}',
        data: auftrag.toJson(),
      );
      return true;
    } catch (_) {
      // Offline: Kein Fehler für den Fahrer, bleibt lokal gespeichert
      return false;
    }
  }

  /// 4. Tagesabschluss-Export (JSON + CSV) erstellen & teilen/speichern
  Future<void> exportDayClosing(Tour tour) async {
    final dir = await getApplicationDocumentsDirectory();
    final timestamp = DateTime.now().millisecondsSinceEpoch;
    final datum = tour.datum; // Format: "2026-12-09"
    final fahrerNr = tour.fahrerNummer;

    final jsonFile = File(tour.softdrinkPfandkatalog == null
        ? '${dir.path}/export_${tour.tourId}_$timestamp.json'
        : '${dir.path}/export_$timestamp.json');
    await jsonFile.writeAsString(
      const JsonEncoder.withIndent('  ').convert(
          tour.softdrinkPfandkatalog == null
              ? tour.toJson()
              : erstelleSoftdrinkRueckmeldung(tour)),
    );

    if (tour.softdrinkPfandkatalog != null) {
      // Softdrink2000-Integration: Zusätzliche Belegerstellung-Datei in app_transfer/
      await _exportBelegerstellungToAppTransfer(tour, datum, fahrerNr);

      final report = File('${dir.path}/kontrolle_$timestamp.txt');
      await report.writeAsString(erstelleSoftdrinkVorschau(tour));
      final result = await Share.shareXFiles(
        [XFile(jsonFile.path), XFile(report.path)],
        subject: 'Fahrer-Rückmeldung ${tour.tourId} – keine Verbuchung',
      );
      if (result.status == ShareResultStatus.dismissed) {
        throw StateError(
            'Die Übergabe wurde nicht bestätigt. Die Tour bleibt auf dem Gerät gespeichert.');
      }
      return;
    }

    // CSV-Export für Buchhaltung / Übersicht
    final csvBuffer = StringBuffer();
    csvBuffer.writeln(
        'AuftragID;BelegTyp;KdNr;Kunde;Status;ZahlungsartSoll;ZahlungsartIst;EndsummeBrutto');
    for (final a in tour.auftraege) {
      csvBuffer.writeln(
          '${a.auftragId};${a.belegTyp.name};${a.kunde.kdNr};"${a.kunde.name}";${a.status.name};${a.zahlungsArtSoll.name};${a.zahlungsArtIst.name};${a.endSummeBrutto.toStringAsFixed(2)}');
    }
    final csvFile = File('${dir.path}/export_${tour.tourId}_$timestamp.csv');
    await csvFile.writeAsString(csvBuffer.toString());

    await Share.shareXFiles(
      [XFile(jsonFile.path), XFile(csvFile.path)],
      subject:
          'Tagesabschluss Tour ${tour.tourId} (Fahrer ${tour.fahrerNummer})',
    );
  }

  /// Exportiere Belegerstellung als separate JSON-Datei in app_transfer/
  /// Format: belegerstellung_FAHRERNR_DATUM.json
  /// Wird für FoxPro Rechnungskorrektur-Import verwendet
  Future<void> _exportBelegerstellungToAppTransfer(
    Tour tour,
    String datum,
    String fahrerNr,
  ) async {
    // Versuche app_transfer/ Ordner zu finden
    // Typischerweise: c:\softdrink2000\app_transfer\ oder ähnlich
    // Bei Tests: Fallback zu getApplicationDocumentsDirectory()
    final appTransferDir = Directory(r'c:\softdrink2000\app_transfer');
    Directory exportDir = appTransferDir;

    if (!appTransferDir.existsSync()) {
      // Fallback für Tests/Entwicklung
      final docDir = await getApplicationDocumentsDirectory();
      exportDir = Directory('${docDir.path}/app_transfer');
      if (!exportDir.existsSync()) {
        exportDir.createSync(recursive: true);
      }
    }

    // Belegkorrektionen extrahieren
    final belegkorrektionen = erstelleBelegkorrektionen(tour);
    if (belegkorrektionen.isEmpty) {
      // Keine Änderungen: keine Belegerstellung nötig
      return;
    }

    // Belegerstellung-JSON zusammenstellen
    final belegerstellung = <String, dynamic>{
      'format': 'belegerstellung_v2',
      'export_datum': datum,
      'export_zeit': DateTime.now().toIso8601String().split('T')[1], // HH:MM:SS
      'fahrer_nr': fahrerNr,
      'fahrer_name': tour.fahrerName,
      'tour_id': tour.tourId,
      'ruckmeldungen': belegkorrektionen,
      'control_summary': <String, dynamic>{
        'total_auftraege': tour.auftraege.length,
        'auftraege_mit_aenderungen': belegkorrektionen.length,
        'hinweise': _generiereHinweise(tour),
      },
    };

    // Dateiname: belegerstellung_FAHRERNR_DATUM.json
    final fileName = 'belegerstellung_${fahrerNr}_$datum.json';
    final filePath = '${exportDir.path}/$fileName';
    final file = File(filePath);

    await file.writeAsString(
      const JsonEncoder.withIndent('  ').convert(belegerstellung),
    );
  }

  /// Generiere Hinweise für den Belegerstellung-Summary
  List<String> _generiereHinweise(Tour tour) {
    final hinweise = <String>[];

    for (final auftrag in tour.auftraege) {
      // Mengenabweichungen
      for (final pos in auftrag.positionen) {
        if (pos.mengeIst != pos.mengeSoll) {
          hinweise.add(
              'Mengenabweichung: Auftrag ${auftrag.auftragId}, Position ${pos.pos} (Soll: ${pos.mengeSoll}, Ist: ${pos.mengeIst})');
        }
      }

      // Leergut-Rückgaben
      if (auftrag.leergutRueckgabe.isNotEmpty) {
        hinweise.add(
            'Leergut-Rückgaben: Auftrag ${auftrag.auftragId}, ${auftrag.leergutRueckgabe.length} Gebinde');
      }

      // Zahlungsart-Änderungen (falls relevant)
      if (auftrag.zahlungsArtIst != auftrag.zahlungsArtSoll) {
        hinweise.add(
            'Zahlungsart geändert: Auftrag ${auftrag.auftragId} (${auftrag.zahlungsArtSoll.name} → ${auftrag.zahlungsArtIst.name})');
      }
    }

    return hinweise;
  }

  Map<String, dynamic> erstelleSoftdrinkRueckmeldung(Tour tour) {
    final json = tour.toJson();
    json['format'] = 'softdrink2000_rueckmeldung_v2';
    json.remove('tageskasse_bar_soll');
    final auftraege = json['auftraege'] as List<Map<String, dynamic>>;
    for (final order in auftraege) {
      order['kontrollbetrag'] = order.remove('endsumme_brutto');
      order.remove('positionen_final');
      order.remove('zahlungsart_ist');
    }

    // Füge Belegerstellungs-Metadaten hinzu (optional, für Admin-Review)
    // Die eigentliche Belegerstellung erfolgt manuell oder über FoxPro-Automation
    json['belegkorrektionen'] = erstelleBelegkorrektionen(tour);

    return json;
  }

  String erstelleSoftdrinkVorschau(Tour tour) {
    String sicher(String value) =>
        value.replaceAll('\r', ' ').replaceAll('\n', ' ');
    final ausgabe = StringBuffer()
      ..writeln('FAHRER-RUECKMELDUNG V1')
      ..writeln('KONTROLLBERICHT - KEINE RECHNUNG UND KEINE VERBUCHUNG')
      ..writeln('Tour: ${sicher(tour.tourId)}')
      ..writeln('Fahrer: ${sicher(tour.fahrerNummer)}')
      ..writeln('Datum: ${sicher(tour.datum)}');
    for (final auftrag in tour.auftraege) {
      final original = auftrag.softdrinkOriginal;
      if (original == null) {
        throw StateError(
            'Die Tour enthält einen Auftrag ohne Softdrink-Originaldaten.');
      }
      ausgabe
        ..writeln()
        ..writeln(
            'Auftrag: ${sicher(auftrag.auftragId)} | Rechnung: ${original['re_nr']} | Status: ${auftrag.status.name}')
        ..writeln(
            'Kunde: ${sicher(auftrag.kunde.kdNr)} ${sicher(auftrag.kunde.name)}')
        ..writeln('Zahlungsart ursprünglich: ${auftrag.zahlungsArtSoll.name}')
        ..writeln(
            'Positionen (Ist-Menge nur bei erledigtem Auftrag bestätigt):');
      for (final pos in auftrag.positionen) {
        ausgabe.writeln(
            '  ${sicher(pos.artNr)} ${sicher(pos.bezeichnung)}: bestellt ${pos.mengeSoll}, Ist-Menge ${pos.mengeIst}');
      }
      ausgabe
          .writeln('Bereits gebuchtes Leergut (im Originalbetrag enthalten):');
      for (final item in original['leergut_vorhanden'] as List) {
        ausgabe.writeln(
            '  ${sicher(item['gebinde_id'] as String)} ${sicher(item['bezeichnung'] as String)}: ${item['menge']}, Ausgangswert ${item['betrag_gesamt']} EUR');
      }
      ausgabe.writeln('Neue Rückgaben (Katalogwerte vor Steuerbehandlung):');
      for (final item in auftrag.leergutRueckgabe) {
        ausgabe.writeln(
            '  ${sicher(item.gebindeId)} ${sicher(item.bezeichnung)}: ${item.menge} x ${item.pfandEinzel.toStringAsFixed(2)} EUR');
      }
      ausgabe
        ..writeln(
            'Kontrollbetrag: ${auftrag.endSummeBrutto.toStringAsFixed(2)} EUR')
        ..writeln('Fahrernotiz: ${sicher(auftrag.fahrerNotiz)}')
        ..writeln(
            'Belegkorrektur und Buchung separat in Softdrink2000 prüfen.');
    }
    return ausgabe.toString();
  }

  /// Extrahiere Belegerstellung-Daten aus einer Rückmeldungs-Tour
  /// für die FoxPro-seitige Verbuchung
  List<Map<String, dynamic>> erstelleBelegkorrektionen(Tour tour) {
    final korrektionen = <Map<String, dynamic>>[];

    for (final auftrag in tour.auftraege) {
      if (auftrag.softdrinkOriginal == null) {
        continue; // Keine Softdrink-Daten, nicht relevant
      }

      // Nur bei Mengenänderungen oder neuen Leergut-Rückgaben
      final hatMengenAenderungen = auftrag.positionen
          .any((pos) => pos.mengeIst != pos.mengeSoll);
      final hatLeergutRueckgaben = auftrag.leergutRueckgabe.isNotEmpty;

      if (!hatMengenAenderungen && !hatLeergutRueckgaben) {
        continue;
      }

      // Belegerstellung für FoxPro-Import
      final beleg = <String, dynamic>{
        'rechnungsnummer': auftrag.softdrinkOriginal!['re_nr'],
        'auftrag_id': auftrag.auftragId,
        'kund_nr': auftrag.kunde.kdNr,
        'kunde_name': auftrag.kunde.name,
        'fahrer_nummer': tour.fahrerNummer,
        'rueckmelde_datum': tour.datum,
        'belegtyp': auftrag.belegTyp.name,
        'kontrollbetrag_cent': (auftrag.endSummeBrutto * 100).toInt(),

        // Positionen mit Mengenänderungen
        'mengen_aenderungen': <Map<String, dynamic>>[
          for (var i = 0; i < auftrag.positionen.length; i++)
            if (auftrag.positionen[i].mengeIst !=
                auftrag.positionen[i].mengeSoll)
              {
                'position_index': i,
                'art_nr': auftrag.positionen[i].artNr,
                'menge_soll': auftrag.positionen[i].mengeSoll,
                'menge_ist': auftrag.positionen[i].mengeIst,
                'menge_differenz':
                    auftrag.positionen[i].mengeSoll -
                        auftrag.positionen[i].mengeIst,
                'steuersatz_prozent': auftrag.positionen[i].steuersatz,
              }
        ],

        // Leergut-Verbuchungen zum Kundenlager
        'leergut_verbuchungen': <Map<String, dynamic>>[
          for (final lg in auftrag.leergutRueckgabe)
            {
              'gebinde_id': lg.gebindeId,
              'gebinde_bezeichnung': lg.bezeichnung,
              'menge': lg.menge,
              'pfand_einzel_cent': (lg.pfandEinzel * 100).toInt(),
              'lagerbestand_typ': 'KUNDENLAGER',
            }
        ],
      };

      korrektionen.add(beleg);
    }

    return korrektionen;
  }

  /// Realistische Demo-Tour (Login mit Fahrernummer 999)
  Tour _getDemoTour(String fahrerNr) {
    return Tour(
      tourId: 'TOUR-2026-01',
      datum: DateTime.now().toIso8601String().split('T').first,
      fahrerNummer: fahrerNr,
      fahrerName: 'Max Mustermann (Test)',
      auftraege: [
        Auftrag(
          auftragId: 'RE-2026-1001',
          belegTyp: BelegTyp.rechnung,
          zahlungsArtSoll: ZahlungsArt.bar,
          sortIndex: 0,
          kunde: Kunde(
            kdNr: '11166',
            name: 'Alpha Getränke · Lorenz Huber',
            strasse: 'Bretonischer Ring 12',
            plz: '85630',
            ort: 'Grasbrunn',
            telefon: '+49 89 123456',
            bemerkung: 'Hintereingang nutzen, Pfand steht links im Hof.',
          ),
          positionen: [
            AuftragsPosition(
              pos: 1,
              artNr: '1010',
              bezeichnung: 'Helles Vollbier 20x0,5l',
              mengeSoll: 8,
              einzelPreisBrutto: 16.90,
              pfandEinzel: 3.10,
            ),
            AuftragsPosition(
              pos: 2,
              artNr: '2040',
              bezeichnung: 'Mineralwasser Classic 12x0,7l',
              mengeSoll: 5,
              einzelPreisBrutto: 6.50,
              pfandEinzel: 3.30,
            ),
          ],
        ),
        Auftrag(
          auftragId: 'LS-2026-1002',
          belegTyp: BelegTyp.lieferschein,
          zahlungsArtSoll: ZahlungsArt.rechnung,
          sortIndex: 1,
          kunde: Kunde(
            kdNr: '11204',
            name: 'Gasthof zum Hirsch',
            strasse: 'Kirchenstraße 4',
            plz: '85630',
            ort: 'Grasbrunn',
            telefon: '+49 89 987654',
            bemerkung: 'Lieferschein – keine Preise auf Beleg! Kellerluke.',
          ),
          positionen: [
            AuftragsPosition(
              pos: 1,
              artNr: '1010',
              bezeichnung: 'Helles Vollbier 20x0,5l',
              mengeSoll: 12,
              einzelPreisBrutto: 16.90,
              pfandEinzel: 3.10,
            ),
            AuftragsPosition(
              pos: 2,
              artNr: '3015',
              bezeichnung: 'Apfelschorle 12x0,7l',
              mengeSoll: 4,
              einzelPreisBrutto: 9.80,
              pfandEinzel: 3.30,
            ),
          ],
        ),
        Auftrag(
          auftragId: 'RE-2026-1003',
          belegTyp: BelegTyp.rechnung,
          zahlungsArtSoll: ZahlungsArt.rechnung,
          sortIndex: 2,
          kunde: Kunde(
            kdNr: '11310',
            name: 'Büro-Service TechPark',
            strasse: 'Am Technologiepark 8',
            plz: '85630',
            ort: 'Grasbrunn',
            bemerkung: 'Anmeldung am Empfang, 2. OG mit Lastenaufzug.',
          ),
          positionen: [
            AuftragsPosition(
              pos: 1,
              artNr: '2040',
              bezeichnung: 'Mineralwasser Classic 12x0,7l',
              mengeSoll: 10,
              einzelPreisBrutto: 6.50,
              pfandEinzel: 3.30,
            ),
          ],
        ),
      ],
    );
  }
}
