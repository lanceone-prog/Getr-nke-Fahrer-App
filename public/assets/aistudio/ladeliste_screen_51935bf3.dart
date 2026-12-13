import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/tour_models.dart';
import '../providers/tour_provider.dart';
import '../widgets/status_header.dart';

class LadelisteScreen extends StatelessWidget {
  const LadelisteScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<TourProvider>();
    final tour = provider.aktuelleTour!;

    // Alle Artikel der Tour nach Artikelnummer gruppieren
    final Map<String, _LadeArtikelInfo> artikelMap = {};

    for (final auftrag in tour.auftraege) {
      for (final pos in auftrag.positionen) {
        artikelMap.putIfAbsent(
          pos.artNr,
          () => _LadeArtikelInfo(
            artNr: pos.artNr,
            bezeichnung: pos.bezeichnung,
          ),
        );
        artikelMap[pos.artNr]!.sollGesamt += pos.mengeSoll;
        artikelMap[pos.artNr]!.istGeladenGesamt += pos.mengeIst;

        if (auftrag.status == AuftragsStatus.erledigt) {
          artikelMap[pos.artNr]!.bereitsAusgeliefert += pos.mengeIst;
        }
      }
      // Bruch abziehen vom LKW-Bestand
      for (final bruch in auftrag.bruchUndZugaben) {
        if (artikelMap.containsKey(bruch.artNr)) {
          artikelMap[bruch.artNr]!.bruchMenge += bruch.menge;
        }
      }
    }

    // Aufgenommenes Leergut summieren
    final Map<String, int> leergutAnBord = {};
    for (final auftrag in tour.auftraege) {
      for (final lg in auftrag.leergutRueckgabe) {
        leergutAnBord[lg.bezeichnung] =
            (leergutAnBord[lg.bezeichnung] ?? 0) + lg.menge;
      }
    }

    final artikelListe = artikelMap.values.toList();

    return Scaffold(
      appBar: const StatusHeader(title: 'Ladeliste & LKW-Bestand'),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const Text(
            'Vollgut (Geladen / Noch auf dem LKW)',
            style: TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
          ),
          const SizedBox(height: 4),
          const Text(
            'Falls im Lager Ware fehlt, hier vor Abfahrt die Menge reduzieren:',
            style: TextStyle(color: Colors.grey),
          ),
          const SizedBox(height: 12),
          ...artikelListe.map((item) {
            final nochAnBord = item.istGeladenGesamt -
                item.bereitsAusgeliefert -
                item.bruchMenge;
            return Card(
              margin: const EdgeInsets.only(bottom: 10),
              child: Padding(
                padding: const EdgeInsets.all(14),
                child: Row(
                  children: [
                    Expanded(
                      flex: 3,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            item.bezeichnung,
                            style: const TextStyle(
                                fontSize: 17, fontWeight: FontWeight.bold),
                          ),
                          Text(
                            'Art.-Nr: ${item.artNr} · Bestellt: ${item.sollGesamt} · Ausgeliefert: ${item.bereitsAusgeliefert}',
                            style: const TextStyle(fontSize: 13),
                          ),
                        ],
                      ),
                    ),
                    // Live-Anzeige: Noch an Bord
                    Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 12, vertical: 8),
                      decoration: BoxDecoration(
                        color: Colors.blue.shade50,
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: Column(
                        children: [
                          const Text('An Bord', style: TextStyle(fontSize: 11)),
                          Text(
                            '$nochAnBord',
                            style: TextStyle(
                              fontSize: 20,
                              fontWeight: FontWeight.bold,
                              color: Colors.blue.shade900,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 16),
                    // Mengenkorrektur vor Abfahrt (- / +)
                    Row(
                      children: [
                        IconButton.filledTonal(
                          iconSize: 28,
                          onPressed: item.istGeladenGesamt > 0
                              ? () => _reduziereArtikelInTour(
                                  context, tour, item.artNr)
                              : null,
                          icon: const Icon(Icons.remove),
                        ),
                        Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 12),
                          child: Text(
                            '${item.istGeladenGesamt}',
                            style: const TextStyle(
                                fontSize: 20, fontWeight: FontWeight.bold),
                          ),
                        ),
                        IconButton.filledTonal(
                          iconSize: 28,
                          onPressed: item.istGeladenGesamt < item.sollGesamt
                              ? () => _erhoeheArtikelInTour(
                                  context, tour, item.artNr)
                              : null,
                          icon: const Icon(Icons.add),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            );
          }),
          const SizedBox(height: 24),
          const Text(
            'Aufgenommenes Leergut an Bord',
            style: TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
          ),
          const SizedBox(height: 8),
          if (leergutAnBord.isEmpty)
            const Card(
              child: Padding(
                padding: EdgeInsets.all(16),
                child: Text('Noch kein Leergut auf dieser Tour aufgenommen.'),
              ),
            )
          else
            ...leergutAnBord.entries.map(
              (entry) => Card(
                child: ListTile(
                  leading: const Icon(Icons.recycling, color: Colors.green),
                  title: Text(entry.key,
                      style: const TextStyle(fontWeight: FontWeight.bold)),
                  trailing: Text(
                    '${entry.value} Stk.',
                    style: const TextStyle(
                        fontSize: 18, fontWeight: FontWeight.bold),
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }

  /// Reduziert die Menge um 1 beim letzten noch offenen Kunden mit diesem Artikel
  void _reduziereArtikelInTour(
      BuildContext context, Tour tour, String artNr) {
    for (final auftrag in tour.auftraege.reversed) {
      if (auftrag.status == AuftragsStatus.offen) {
        for (final pos in auftrag.positionen) {
          if (pos.artNr == artNr && pos.mengeIst > 0) {
            pos.mengeIst -= 1;
            context.read<TourProvider>().updateAuftrag(auftrag);
            return;
          }
        }
      }
    }
  }

  /// Erhöht eine zuvor gekürzte Menge wieder bis maximal Soll-Menge
  void _erhoeheArtikelInTour(BuildContext context, Tour tour, String artNr) {
    for (final auftrag in tour.auftraege) {
      if (auftrag.status == AuftragsStatus.offen) {
        for (final pos in auftrag.positionen) {
          if (pos.artNr == artNr && pos.mengeIst < pos.mengeSoll) {
            pos.mengeIst += 1;
            context.read<TourProvider>().updateAuftrag(auftrag);
            return;
          }
        }
      }
    }
  }
}

class _LadeArtikelInfo {
  final String artNr;
  final String bezeichnung;
  int sollGesamt = 0;
  int istGeladenGesamt = 0;
  int bereitsAusgeliefert = 0;
  int bruchMenge = 0;

  _LadeArtikelInfo({required this.artNr, required this.bezeichnung});
}
