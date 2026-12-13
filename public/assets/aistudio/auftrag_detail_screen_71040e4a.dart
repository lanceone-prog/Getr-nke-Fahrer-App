import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import 'package:provider/provider.dart';
import 'package:url_launcher/url_launcher.dart';
import '../models/tour_models.dart';
import '../providers/tour_provider.dart';
import '../providers/pfand_provider.dart';
import '../widgets/maps_navigation.dart';
import '../widgets/status_header.dart';
import 'abschluss_screen.dart';
import 'leergut_dialog.dart';

class AuftragDetailScreen extends StatefulWidget {
  final Auftrag auftrag;
  const AuftragDetailScreen({super.key, required this.auftrag});

  @override
  State<AuftragDetailScreen> createState() => _AuftragDetailScreenState();
}

class _AuftragDetailScreenState extends State<AuftragDetailScreen> {
  late TextEditingController _notizController;

  @override
  void initState() {
    super.initState();
    _notizController = TextEditingController(text: widget.auftrag.fahrerNotiz);
  }

  @override
  void dispose() {
    _notizController.dispose();
    super.dispose();
  }

  void _saveChanges() {
    widget.auftrag.fahrerNotiz = _notizController.text;
    context.read<TourProvider>().updateAuftrag(widget.auftrag);
    setState(() {});
  }

  @override
  Widget build(BuildContext context) {
    final a = widget.auftrag;
    final isRechnung = a.belegTyp == BelegTyp.rechnung;

    return Scaffold(
      appBar: StatusHeader(
        title: '${a.kunde.name} (${isRechnung ? "Rechnung" : "Lieferschein"})',
      ),
      body: LayoutBuilder(
        builder: (context, bodyConstraints) => Column(
          children: [
            Expanded(
              child: ListView(
                children: [
                  // 1. Kunden-Kopfdaten & Bemerkungen
                  Container(
                    padding: const EdgeInsets.all(16),
                    color: Colors.blueGrey.shade50,
                    child: Row(
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                'Kd-Nr: ${a.kunde.kdNr} · ${a.kunde.vollstaendigeAdresse}',
                                style: const TextStyle(
                                    fontSize: 16, fontWeight: FontWeight.bold),
                              ),
                              if (a.kunde.bemerkung.isNotEmpty)
                                Container(
                                  margin: const EdgeInsets.only(top: 6),
                                  padding: const EdgeInsets.all(8),
                                  decoration: BoxDecoration(
                                    color: Colors.amber.shade100,
                                    borderRadius: BorderRadius.circular(8),
                                  ),
                                  child: Row(
                                    children: [
                                      const Icon(Icons.info_outline,
                                          color: Colors.orange),
                                      const SizedBox(width: 8),
                                      Expanded(
                                        child: Text(
                                          a.kunde.bemerkung,
                                          style: const TextStyle(
                                              fontWeight: FontWeight.bold),
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                            ],
                          ),
                        ),
                        if (a.kunde.telefon.isNotEmpty)
                          IconButton.filledTonal(
                            iconSize: 28,
                            tooltip: 'Kunde anrufen',
                            onPressed: () =>
                                launchUrl(Uri.parse('tel:${a.kunde.telefon}')),
                            icon: const Icon(Icons.phone),
                          ),
                        const SizedBox(width: 8),
                        IconButton.filledTonal(
                          iconSize: 28,
                          tooltip: 'Einzelnavigation starten',
                          onPressed: () =>
                              startKundenNavigation(context, a.kunde),
                          icon: const Icon(Icons.directions),
                        ),
                      ],
                    ),
                  ),
                  // 2. Positionsliste (inkl. automatischer Minus-Positionen am Ende)
                  Padding(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        ...a.belegPositionenMitStorno.map((pos) {
                          if (pos.isAutoMinusPosition) {
                            return Card(
                              color: Colors.red.shade50,
                              child: ListTile(
                                leading: const Icon(Icons.remove_circle,
                                    color: Colors.red),
                                title: Text(
                                  pos.bezeichnung,
                                  style: const TextStyle(
                                      color: Colors.red,
                                      fontWeight: FontWeight.bold),
                                ),
                                subtitle: isRechnung &&
                                        a.softdrinkOriginal == null
                                    ? Text(
                                        'Korrektur inkl. Pfand: ${(pos.mengeIst * (pos.einzelPreisBrutto + pos.pfandEinzel)).toStringAsFixed(2)} €')
                                    : null,
                                trailing: Text(
                                  '${pos.mengeIst} Stk.',
                                  style: const TextStyle(
                                      fontSize: 18,
                                      fontWeight: FontWeight.bold,
                                      color: Colors.red),
                                ),
                              ),
                            );
                          }

                          return Card(
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Row(
                                children: [
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          pos.bezeichnung,
                                          style: const TextStyle(
                                              fontSize: 17,
                                              fontWeight: FontWeight.bold),
                                        ),
                                        Text(
                                          a.softdrinkOriginal != null
                                              ? 'Bestellt: ${pos.mengeSoll}'
                                              : isRechnung
                                                  ? 'Bestellt: ${pos.mengeSoll} · Preis: ${pos.einzelPreisBrutto.toStringAsFixed(2)} € + ${pos.pfandEinzel.toStringAsFixed(2)} € Pfand'
                                                  : 'Bestellt: ${pos.mengeSoll} · Pfand: ${pos.pfandEinzel.toStringAsFixed(2)} € je Einheit',
                                        ),
                                      ],
                                    ),
                                  ),
                                  IconButton.filledTonal(
                                    iconSize: 28,
                                    onPressed: pos.mengeIst > 0
                                        ? () {
                                            pos.mengeIst -= 1;
                                            _saveChanges();
                                          }
                                        : null,
                                    icon: const Icon(Icons.remove),
                                  ),
                                  Padding(
                                    padding: const EdgeInsets.symmetric(
                                        horizontal: 14),
                                    child: Text(
                                      '${pos.mengeIst}',
                                      style: const TextStyle(
                                          fontSize: 22,
                                          fontWeight: FontWeight.bold),
                                    ),
                                  ),
                                  IconButton.filledTonal(
                                    iconSize: 28,
                                    onPressed: pos.mengeIst < pos.mengeSoll
                                        ? () {
                                            pos.mengeIst += 1;
                                            _saveChanges();
                                          }
                                        : null,
                                    icon: const Icon(Icons.add),
                                  ),
                                ],
                              ),
                            ),
                          );
                        }),

                        if (a.softdrinkOriginal != null &&
                            (a.softdrinkOriginal!['leergut_vorhanden'] as List)
                                .isNotEmpty) ...[
                          const SizedBox(height: 12),
                          const Text('Bereits in Softdrink2000 gebucht:',
                              style: TextStyle(fontWeight: FontWeight.bold)),
                          ...(a.softdrinkOriginal!['leergut_vorhanden'] as List)
                              .map((item) => ListTile(
                                    dense: true,
                                    title: Text(
                                        '${item['menge']}x ${item['bezeichnung']}'),
                                    subtitle: const Text(
                                        'Bereits im Originalbetrag berücksichtigt'),
                                  )),
                        ],

                        // Zurückgenommenes Leergut anzeigen
                        if (a.leergutRueckgabe.isNotEmpty) ...[
                          const SizedBox(height: 12),
                          const Text('Erfasstes Rückpfand / Leergut:',
                              style: TextStyle(fontWeight: FontWeight.bold)),
                          ...a.leergutRueckgabe.map(
                            (lg) => ListTile(
                              dense: true,
                              leading: const Icon(Icons.recycling,
                                  color: Colors.green),
                              title: Text('${lg.menge}x ${lg.bezeichnung}'),
                              trailing: Text(
                                '${a.softdrinkOriginal == null ? '-' : ''}${(lg.menge * lg.pfandEinzel).toStringAsFixed(2)} €${a.softdrinkOriginal != null ? " Katalogwert vor Steuer" : ""}',
                                style: const TextStyle(
                                    color: Colors.green,
                                    fontWeight: FontWeight.bold),
                              ),
                            ),
                          ),
                        ],

                        // Fahrer-Notiz (inkl. dauerhaft merken)
                        const SizedBox(height: 16),
                        TextField(
                          controller: _notizController,
                          onChanged: (_) => _saveChanges(),
                          decoration: const InputDecoration(
                            labelText:
                                'Fahrer-Bemerkung (Tastatur-Mikrofon nutzen)',
                            border: OutlineInputBorder(),
                          ),
                        ),
                        if (a.softdrinkOriginal == null)
                          CheckboxListTile(
                            value: a.notizDauerhaftMerken,
                            title: const Text(
                                'Notiz dauerhaft für diesen Kunden in Warenwirtschaft speichern'),
                            onChanged: (val) {
                              a.notizDauerhaftMerken = val ?? false;
                              _saveChanges();
                            },
                          ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            // 3. Summenleiste & Aktionsbuttons unten
            Container(
              decoration: BoxDecoration(
                color: Theme.of(context).cardColor,
                boxShadow: const [
                  BoxShadow(blurRadius: 8, color: Colors.black12)
                ],
              ),
              child: SafeArea(
                top: false,
                child: ConstrainedBox(
                  constraints: BoxConstraints(
                      maxHeight: bodyConstraints.maxHeight * 0.6),
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        if (isRechnung)
                          Padding(
                            padding: const EdgeInsets.only(bottom: 12),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  a.softdrinkOriginal != null
                                      ? 'Abgleich für Softdrink2000; Belegkorrektur erforderlich.'
                                      : 'Waren + Pfand: ${(a.warenWertGesamt + a.lieferPfandGesamt).toStringAsFixed(2)} €  |  Rückpfand: -${a.rueckPfandGesamt.toStringAsFixed(2)} €',
                                  style: const TextStyle(fontSize: 15),
                                ),
                                Text(
                                  '${a.softdrinkOriginal != null ? "Kontrollbetrag" : "Rundsumme"}: ${a.endSummeBrutto.toStringAsFixed(2)} €',
                                  style: const TextStyle(
                                      fontSize: 22,
                                      fontWeight: FontWeight.bold,
                                      color: Colors.blue),
                                ),
                              ],
                            ),
                          ),
                        if (!isRechnung)
                          Padding(
                            padding: const EdgeInsets.only(bottom: 12),
                            child: Text(
                              'Lieferpfand: ${a.lieferPfandGesamt.toStringAsFixed(2)} €  |  Rückpfand: ${a.rueckPfandGesamt.toStringAsFixed(2)} €',
                              style: const TextStyle(fontSize: 15),
                            ),
                          ),
                        LayoutBuilder(
                          builder: (context, constraints) {
                            final textScale =
                                MediaQuery.textScalerOf(context).scale(1);
                            final columns =
                                constraints.maxWidth >= 720 * textScale
                                    ? 4
                                    : constraints.maxWidth >= 280
                                        ? 2
                                        : 1;
                            final buttonWidth =
                                (constraints.maxWidth - 10 * (columns - 1)) /
                                    columns;
                            return Wrap(
                              spacing: 10,
                              runSpacing: 10,
                              children: [
                                SizedBox(
                                  width: buttonWidth,
                                  child: ElevatedButton.icon(
                                    style: ElevatedButton.styleFrom(
                                      backgroundColor: Colors.teal,
                                      foregroundColor: Colors.white,
                                      minimumSize: const Size(0, 54),
                                      padding: const EdgeInsets.symmetric(
                                          horizontal: 8),
                                    ),
                                    onPressed: () async {
                                      final pfand =
                                          context.read<PfandProvider>();
                                      final softdrinkKatalog = context
                                          .read<TourProvider>()
                                          .aktuelleTour
                                          ?.softdrinkPfandkatalog;
                                      if (a.softdrinkOriginal != null &&
                                          softdrinkKatalog == null) {
                                        ScaffoldMessenger.of(context)
                                            .showSnackBar(
                                          const SnackBar(
                                              content: Text(
                                                  'Der Pfandkatalog der Tour fehlt.')),
                                        );
                                        return;
                                      }
                                      if (a.softdrinkOriginal == null &&
                                          (pfand.isLoading ||
                                              pfand.error != null)) {
                                        ScaffoldMessenger.of(context)
                                            .showSnackBar(
                                          SnackBar(
                                              content: Text(pfand.error ??
                                                  'Pfandartikel werden noch geladen.')),
                                        );
                                        return;
                                      }
                                      await showDialog(
                                        context: context,
                                        builder: (_) => LeergutDialog(
                                            auftrag: a,
                                            katalog: softdrinkKatalog ??
                                                pfand.artikel),
                                      );
                                      _saveChanges();
                                    },
                                    icon: const Icon(Icons.recycling),
                                    label: const Text('Pfand / Leergut',
                                        textAlign: TextAlign.center),
                                  ),
                                ),
                                SizedBox(
                                  width: buttonWidth,
                                  child: OutlinedButton.icon(
                                    style: OutlinedButton.styleFrom(
                                        minimumSize: const Size(0, 54),
                                        padding: const EdgeInsets.symmetric(
                                            horizontal: 8)),
                                    onPressed: () => _showBruchDialog(a),
                                    icon:
                                        const Icon(Icons.broken_image_outlined),
                                    label: const Text('Bruch'),
                                  ),
                                ),
                                SizedBox(
                                  width: buttonWidth,
                                  child: OutlinedButton.icon(
                                    style: OutlinedButton.styleFrom(
                                      minimumSize: const Size(0, 54),
                                      padding: const EdgeInsets.symmetric(
                                          horizontal: 8),
                                      foregroundColor: Colors.red,
                                    ),
                                    onPressed: () => _handleNotAtHome(a),
                                    icon: const Icon(Icons.person_off),
                                    label: const Text('Nicht da'),
                                  ),
                                ),
                                SizedBox(
                                  width: buttonWidth,
                                  child: ElevatedButton.icon(
                                    style: ElevatedButton.styleFrom(
                                      backgroundColor: Colors.green.shade700,
                                      foregroundColor: Colors.white,
                                      minimumSize: const Size(0, 54),
                                      padding: const EdgeInsets.symmetric(
                                          horizontal: 8),
                                    ),
                                    onPressed: () => _proceedToAbschluss(a),
                                    icon: const Icon(Icons.check_circle),
                                    label: const Text('Auftrag abschließen',
                                        textAlign: TextAlign.center,
                                        style: TextStyle(fontSize: 17)),
                                  ),
                                ),
                              ],
                            );
                          },
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  /// Plausibilitätsprüfung vor dem Abschluss (Leergut = 0 Warnung)
  void _proceedToAbschluss(Auftrag a) {
    if (a.warnungKeinLeergut) {
      showDialog(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('Kein Leergut erfasst'),
          content: const Text(
              'Es wurde Ware geliefert, aber 0 Leergut eingetragen. Trotzdem zum Abschluss gehen?'),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx),
              child: const Text('Zurück & Pfand erfassen'),
            ),
            ElevatedButton(
              onPressed: () {
                Navigator.pop(ctx);
                Navigator.push(
                  context,
                  MaterialPageRoute(
                      builder: (_) => AbschlussScreen(auftrag: a)),
                );
              },
              child: const Text('Ja, weiter'),
            ),
          ],
        ),
      );
    } else {
      Navigator.push(
        context,
        MaterialPageRoute(builder: (_) => AbschlussScreen(auftrag: a)),
      );
    }
  }

  void _showBruchDialog(Auftrag a) {
    if (a.positionen.isEmpty) return;
    AuftragsPosition selected = a.positionen.first;
    int menge = 1;

    showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (context, setDlg) => AlertDialog(
          title: const Text('Bruch / Zugabe erfassen'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              DropdownButton<AuftragsPosition>(
                isExpanded: true,
                value: selected,
                items: a.positionen
                    .map((p) =>
                        DropdownMenuItem(value: p, child: Text(p.bezeichnung)))
                    .toList(),
                onChanged: (val) => setDlg(() => selected = val!),
              ),
              const SizedBox(height: 12),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  IconButton(
                      onPressed: () =>
                          setDlg(() => menge = menge > 1 ? menge - 1 : 1),
                      icon: const Icon(Icons.remove)),
                  Flexible(
                    child: Text('$menge Stk.',
                        textAlign: TextAlign.center,
                        style: const TextStyle(fontSize: 20)),
                  ),
                  IconButton(
                      onPressed: () => setDlg(() => menge += 1),
                      icon: const Icon(Icons.add)),
                ],
              ),
            ],
          ),
          actions: [
            TextButton(
                onPressed: () => Navigator.pop(ctx),
                child: const Text('Abbrechen')),
            ElevatedButton(
              onPressed: () {
                a.bruchUndZugaben.add(BruchPosition(
                  artNr: selected.artNr,
                  bezeichnung: selected.bezeichnung,
                  menge: menge,
                  typ: 'BRUCH',
                ));
                _saveChanges();
                Navigator.pop(ctx);
              },
              child: const Text('Speichern'),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _handleNotAtHome(Auftrag a) async {
    final picker = ImagePicker();
    final photo = await picker.pickImage(source: ImageSource.camera);
    if (!mounted) return;
    await context.read<TourProvider>().markAsNotAtHome(a, photo?.path);
    if (mounted) Navigator.pop(context);
  }
}
