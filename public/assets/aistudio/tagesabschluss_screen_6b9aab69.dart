import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/tour_models.dart';
import '../providers/tour_provider.dart';
import '../widgets/status_header.dart';

class TagesabschlussScreen extends StatelessWidget {
  const TagesabschlussScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<TourProvider>();
    final tour = provider.aktuelleTour!;
    final erledigt =
        tour.auftraege.where((a) => a.status == AuftragsStatus.erledigt).length;
    final offen =
        tour.auftraege.where((a) => a.status != AuftragsStatus.erledigt).length;

    return Scaffold(
      appBar: const StatusHeader(title: 'Tagesabschluss & Kassensturz'),
      body: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Card(
              color: Colors.orange.shade50,
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  children: [
                    Text(
                        tour.softdrinkPfandkatalog == null
                            ? 'KASSENSTURZ · ZU ÜBERGEBENDES BARGELD'
                            : 'SOFTDRINK2000 · KEIN KASSENSTURZ',
                        style: TextStyle(
                            fontSize: 16, fontWeight: FontWeight.bold)),
                    const SizedBox(height: 8),
                    if (tour.softdrinkPfandkatalog == null)
                      Text(
                        '${tour.tagesKasseBar.toStringAsFixed(2)} €',
                        style: TextStyle(
                            fontSize: 40,
                            fontWeight: FontWeight.bold,
                            color: Colors.orange.shade900),
                      )
                    else
                      const Text(
                          'Kontrollbeträge sind keine Zahlungsaufforderung.'),
                    const SizedBox(height: 8),
                    Text(
                        'Abgeschlossene Stopps: $erledigt · Offene/Nicht angetroffen: $offen'),
                  ],
                ),
              ),
            ),
            const Spacer(),
            SizedBox(
              height: 64,
              child: ElevatedButton.icon(
                style: ElevatedButton.styleFrom(
                  backgroundColor: Colors.blue.shade800,
                  foregroundColor: Colors.white,
                ),
                onPressed: () async {
                  try {
                    await provider.finishDayAndExport();
                    if (!context.mounted) return;
                    if (tour.softdrinkPfandkatalog != null) {
                      final bestaetigt = await showDialog<bool>(
                        context: context,
                        barrierDismissible: false,
                        builder: (context) => AlertDialog(
                          title: const Text('Empfang prüfen'),
                          content: const Text(
                              'Das Teilen bestätigt keinen Empfang. Erst wenn JSON und Kontrollbericht im Büro angekommen und geprüft sind, die lokale Tour löschen. Andernfalls bleibt sie gespeichert.'),
                          actions: [
                            TextButton(
                              onPressed: () => Navigator.pop(context, false),
                              child: const Text('Tour behalten'),
                            ),
                            TextButton(
                              onPressed: () => Navigator.pop(context, true),
                              child:
                                  const Text('Empfang geprüft, Tour löschen'),
                            ),
                          ],
                        ),
                      );
                      if (bestaetigt != true) return;
                      await provider.closeExportedSoftdrinkTour();
                    }
                    if (context.mounted) {
                      Navigator.of(context).popUntil((route) => route.isFirst);
                    }
                  } on Exception catch (error) {
                    if (context.mounted) {
                      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
                          content: Text('Export fehlgeschlagen: $error')));
                    }
                  } on StateError catch (error) {
                    if (context.mounted) {
                      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
                          content: Text('Export fehlgeschlagen: $error')));
                    }
                  }
                },
                icon: const Icon(Icons.upload_file, size: 28),
                label: Text(
                  tour.softdrinkPfandkatalog == null
                      ? 'Tag abschließen & Daten an Warenwirtschaft exportieren'
                      : 'Kontrollbericht teilen',
                  style: TextStyle(fontSize: 18),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
