import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';
import '../models/tour_models.dart';

enum MapsResult {
  gestartet,
  keineStopps,
  ungueltigeAdresse,
  urlZuLang,
  fehlgeschlagen
}

class MapsService {
  static Future<MapsResult> startSortedRoute(
      List<Auftrag> sortierteAuftraege) async {
    final offeneStopps = sortierteAuftraege
        .where((auftrag) => auftrag.status != AuftragsStatus.erledigt)
        .toList();
    if (offeneStopps.isEmpty) return MapsResult.keineStopps;

    if (offeneStopps.any((auftrag) => !_hatAdresse(auftrag.kunde))) {
      return MapsResult.ungueltigeAdresse;
    }

    final uri = offeneStopps.length > 10
        ? Uri(
            scheme: 'https',
            host: 'www.google.com',
            pathSegments: [
              'maps',
              'dir',
              '',
              ...offeneStopps
                  .map((auftrag) => auftrag.kunde.vollstaendigeAdresse),
            ],
          )
        : Uri.https('www.google.com', '/maps/dir/', {
            'api': '1',
            'destination': offeneStopps.last.kunde.vollstaendigeAdresse,
            'travelmode': 'driving',
            if (offeneStopps.length > 1)
              'waypoints': offeneStopps
                  .take(offeneStopps.length - 1)
                  .map((auftrag) => auftrag.kunde.vollstaendigeAdresse)
                  .join('|'),
          });
    if (uri.toString().length > 2048) return MapsResult.urlZuLang;
    if (!await _start(uri)) return MapsResult.fehlgeschlagen;
    return MapsResult.gestartet;
  }

  static Future<MapsResult> navigateToCustomer(Kunde kunde) async {
    if (!_hatAdresse(kunde)) return MapsResult.ungueltigeAdresse;
    final uri = Uri.https('www.google.com', '/maps/dir/', {
      'api': '1',
      'destination': kunde.vollstaendigeAdresse,
      'travelmode': 'driving',
    });
    return await _start(uri) ? MapsResult.gestartet : MapsResult.fehlgeschlagen;
  }

  static bool _hatAdresse(Kunde kunde) =>
      kunde.strasse.trim().isNotEmpty ||
      kunde.plz.trim().isNotEmpty ||
      kunde.ort.trim().isNotEmpty;

  static Future<bool> _start(Uri uri) async {
    try {
      return await launchUrl(uri, mode: LaunchMode.externalApplication);
    } on PlatformException catch (error) {
      debugPrint('Google Maps konnte nicht geöffnet werden: $error');
      return false;
    } on MissingPluginException catch (error) {
      debugPrint('Karten-Integration nicht verfügbar: $error');
      return false;
    }
  }
}
