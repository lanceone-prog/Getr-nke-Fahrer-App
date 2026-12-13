import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/tour_models.dart';
import '../providers/tour_provider.dart';
import '../widgets/status_header.dart';
import 'abschluss_screen.dart';

class FertigeAuftraegeScreen extends StatelessWidget {
  const FertigeAuftraegeScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final tour = context.watch<TourProvider>().aktuelleTour!;
    final erledigte = tour.auftraege
        .where((a) => a.status == AuftragsStatus.erledigt)
        .toList();

    return Scaffold(
      appBar: const StatusHeader(title: 'Fertige Aufträge (Archiv)'),
      body: erledigte.isEmpty
          ? const Center(
              child: Text('Noch keine abgeschlossenen Aufträge vorhanden.'),
            )
          : ListView.builder(
              padding: const EdgeInsets.all(16),
              itemCount: erledigte.length,
              itemBuilder: (context, index) {
                final a = erledigte[index];
                return Card(
                  child: ListTile(
                    leading: const Icon(
                      Icons.check_circle,
                      color: Colors.green,
                      size: 32,
                    ),
                    title: Text(
                      a.kunde.name,
                      style: const TextStyle(fontWeight: FontWeight.bold),
                    ),
                    subtitle: Text(
                      a.softdrinkOriginal == null
                          ? '${a.auftragId} · Zahlungsart: ${a.zahlungsArtIst.name.toUpperCase()}'
                          : '${a.auftragId} · Belegkorrektur erforderlich',
                    ),
                    trailing: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        if (a.belegTyp == BelegTyp.rechnung)
                          Text(
                            '${a.softdrinkOriginal == null ? '' : 'Kontrolle: '}${a.endSummeBrutto.toStringAsFixed(2)} €  ',
                            style: const TextStyle(
                              fontSize: 17,
                              fontWeight: FontWeight.bold,
                            ),
                          ),
                        ElevatedButton.icon(
                          onPressed: () {
                            Navigator.push(
                              context,
                              MaterialPageRoute(
                                builder: (_) => AbschlussScreen(auftrag: a),
                              ),
                            );
                          },
                          icon: const Icon(Icons.print),
                          label: const Text('Nachdruck'),
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
    );
  }
}
