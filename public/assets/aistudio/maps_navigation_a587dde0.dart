import 'package:flutter/material.dart';
import '../models/tour_models.dart';
import '../services/maps_service.dart';

Future<void> startTourNavigation(
    BuildContext context, List<Auftrag> auftraege) async {
  final anzahl = auftraege
      .where((auftrag) => auftrag.status != AuftragsStatus.erledigt)
      .length;
  if (anzahl > 10) {
    final fortfahren = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Lange Route'),
        content: Text(
            'Es werden $anzahl Stopps mit dem älteren Maps-Link übergeben. '
            'Google Maps kann die Anzahl begrenzen oder Ziele auslassen. '
            'Bitte die vollständige Route in Google Maps prüfen.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Abbrechen'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Trotzdem öffnen'),
          ),
        ],
      ),
    );
    if (fortfahren != true || !context.mounted) return;
  }
  if (!context.mounted) return;
  await _zeigeMapsErgebnis(context, MapsService.startSortedRoute(auftraege));
}

Future<void> startKundenNavigation(BuildContext context, Kunde kunde) =>
    _zeigeMapsErgebnis(context, MapsService.navigateToCustomer(kunde));

Future<void> _zeigeMapsErgebnis(
    BuildContext context, Future<MapsResult> ergebnis) async {
  final result = await ergebnis;
  if (!context.mounted) return;
  final message = switch (result) {
    MapsResult.gestartet => null,
    MapsResult.keineStopps => 'Keine offenen Stopps vorhanden.',
    MapsResult.ungueltigeAdresse =>
      'Für mindestens einen Stopp fehlt die Adresse.',
    MapsResult.urlZuLang =>
      'Die Route ist für einen Maps-Link zu lang. Bitte die Tour aufteilen.',
    MapsResult.fehlgeschlagen =>
      'Google Maps konnte nicht geöffnet werden. Bitte Karten-App oder Browser prüfen.',
  };
  if (message != null) {
    ScaffoldMessenger.of(context)
        .showSnackBar(SnackBar(content: Text(message)));
  }
}
