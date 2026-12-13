import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/tour_models.dart';
import '../providers/tour_provider.dart';
import '../widgets/maps_navigation.dart';
import '../widgets/status_header.dart';
import 'auftrag_detail_screen.dart';

class TourListeScreen extends StatelessWidget {
  const TourListeScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<TourProvider>();
    final tour = provider.aktuelleTour!;

    return Scaffold(
      appBar: StatusHeader(
        title: 'Tour Liste (Drag & Drop)',
        extraActions: [
          ElevatedButton.icon(
            style: ElevatedButton.styleFrom(
              backgroundColor: Colors.green.shade700,
              foregroundColor: Colors.white,
            ),
            onPressed: () => startTourNavigation(context, tour.auftraege),
            icon: const Icon(Icons.navigation),
            label: const Text('An Google Maps übergeben'),
          ),
        ],
      ),
      body: ReorderableListView.builder(
        padding: const EdgeInsets.all(16),
        itemCount: tour.auftraege.length,
        onReorder: provider.reorderAuftraege,
        itemBuilder: (context, index) {
          final auftrag = tour.auftraege[index];
          final cardColor = _getAmpelColor(auftrag);

          return Card(
            key: ValueKey(auftrag.auftragId),
            color: cardColor,
            margin: const EdgeInsets.only(bottom: 12),
            elevation: 2,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
              side: BorderSide(color: Colors.grey.shade300),
            ),
            child: ListTile(
              contentPadding:
                  const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
              leading: CircleAvatar(
                radius: 22,
                backgroundColor: Colors.blue.shade800,
                child: Text(
                  '${index + 1}',
                  style: const TextStyle(
                      color: Colors.white,
                      fontWeight: FontWeight.bold,
                      fontSize: 18),
                ),
              ),
              title: Row(
                children: [
                  Expanded(
                    child: Text(
                      auftrag.kunde.name,
                      style: const TextStyle(
                          fontSize: 18, fontWeight: FontWeight.bold),
                    ),
                  ),
                  _buildStatusBadge(auftrag),
                ],
              ),
              subtitle: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const SizedBox(height: 4),
                  Text(
                    auftrag.kunde.vollstaendigeAdresse,
                    style: const TextStyle(fontSize: 15),
                  ),
                  if (auftrag.kunde.bemerkung.isNotEmpty)
                    Padding(
                      padding: const EdgeInsets.only(top: 4),
                      child: Text(
                        'Hinweis: ${auftrag.kunde.bemerkung}',
                        style: TextStyle(
                          color: Colors.red.shade800,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                ],
              ),
              trailing: ReorderableDragStartListener(
                index: index,
                child: const Padding(
                  padding: EdgeInsets.all(8.0),
                  child: Icon(Icons.drag_handle, size: 32),
                ),
              ),
              onTap: () {
                Navigator.push(
                  context,
                  MaterialPageRoute(
                    builder: (_) => AuftragDetailScreen(auftrag: auftrag),
                  ),
                );
              },
            ),
          );
        },
      ),
    );
  }

  Color _getAmpelColor(Auftrag a) {
    if (a.status == AuftragsStatus.erledigt) return Colors.green.shade50;
    if (a.status == AuftragsStatus.nichtAngetroffen) return Colors.red.shade50;
    if (a.belegTyp == BelegTyp.rechnung &&
        a.zahlungsArtSoll == ZahlungsArt.bar) {
      return Colors.orange.shade50; // Barzahlung hervorheben
    }
    return Colors.white;
  }

  Widget _buildStatusBadge(Auftrag a) {
    if (a.status == AuftragsStatus.erledigt) {
      return const Chip(
        label: Text('Erledigt', style: TextStyle(color: Colors.white)),
        backgroundColor: Colors.green,
      );
    }
    if (a.status == AuftragsStatus.nichtAngetroffen) {
      return const Chip(
        label: Text('Nicht angetroffen', style: TextStyle(color: Colors.white)),
        backgroundColor: Colors.red,
      );
    }
    if (a.belegTyp == BelegTyp.lieferschein) {
      return const Chip(label: Text('Lieferschein'));
    }
    if (a.softdrinkOriginal != null) {
      return const Chip(label: Text('Abgleich erforderlich'));
    }
    if (a.zahlungsArtSoll == ZahlungsArt.bar) {
      return Chip(
        label: Text('BAR: ${a.endSummeBrutto.toStringAsFixed(2)} €',
            style: const TextStyle(fontWeight: FontWeight.bold)),
        backgroundColor: Colors.orange.shade200,
      );
    }
    return Chip(
      label: Text('${a.endSummeBrutto.toStringAsFixed(2)} €'),
    );
  }
}
