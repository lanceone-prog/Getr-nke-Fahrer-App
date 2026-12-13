import 'dart:convert';
import 'dart:io';

import 'package:file_picker/file_picker.dart';

import '../models/pfand_katalog.dart';

class PfandImportService {
  Future<List<PfandArtikel>?> waehleDatei() async {
    final result = await FilePicker.platform.pickFiles(
      type: FileType.custom,
      allowedExtensions: ['json'],
    );
    if (result == null) return null;
    final path = result.files.single.path;
    if (path == null) {
      throw const FormatException(
          'Die gewählte Datei kann nicht gelesen werden.');
    }
    return parse(await File(path).readAsString());
  }

  List<PfandArtikel> parse(String content) {
    final dynamic decoded;
    try {
      decoded = jsonDecode(content);
    } on FormatException {
      throw const FormatException('Die Pfanddatei enthält kein gültiges JSON.');
    }
    if (decoded is! Map<String, dynamic> ||
        decoded['format'] != 'softdrink2000_pfand_v1' ||
        decoded['artikel'] is! List ||
        (decoded['artikel'] as List).isEmpty) {
      throw const FormatException(
          'Kein gültiger Softdrink2000-Pfandkatalog oder Katalog ist leer.');
    }
    final result = <PfandArtikel>[];
    final nummern = <String>{};
    for (final entry in decoded['artikel'] as List) {
      if (entry is! Map<String, dynamic> ||
          entry['nummer'] is! String ||
          entry['bezeichnung'] is! String ||
          entry['preis'] is! num) {
        throw const FormatException('Ungültiger Pfandartikel im Katalog.');
      }
      final nummer = (entry['nummer'] as String).trim();
      final name = (entry['bezeichnung'] as String).trim();
      final preis = (entry['preis'] as num).toDouble();
      if (nummer.isEmpty ||
          name.isEmpty ||
          !preis.isFinite ||
          preis < 0 ||
          preis > 9999999.99 ||
          (preis * 100 - (preis * 100).round()).abs() > 0.000001 ||
          !nummern.add(nummer.toLowerCase())) {
        throw FormatException(
            'Pfandartikel "$nummer" ist ungültig oder die Nummer ist doppelt.');
      }
      result.add(PfandArtikel(nummer, name, preis));
    }
    return List.unmodifiable(result);
  }
}
