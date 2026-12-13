import 'dart:convert';
import 'dart:typed_data';
import 'package:flutter/material.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'package:printing/printing.dart';
import 'package:provider/provider.dart';
import 'package:signature/signature.dart';
import '../models/tour_models.dart';
import '../providers/tour_provider.dart';
import '../widgets/status_header.dart';

class AbschlussScreen extends StatefulWidget {
  final Auftrag auftrag;
  const AbschlussScreen({super.key, required this.auftrag});

  @override
  State<AbschlussScreen> createState() => _AbschlussScreenState();
}

class _AbschlussScreenState extends State<AbschlussScreen> {
  final SignatureController _sigController = SignatureController(
    penStrokeWidth: 3,
    penColor: Colors.black,
    exportBackgroundColor: Colors.white,
  );
  final TextEditingController _gegebenController = TextEditingController();
  double _wechselGeld = 0.0;

  @override
  void dispose() {
    _sigController.dispose();
    _gegebenController.dispose();
    super.dispose();
  }

  void _berechneWechselgeld(String val) {
    final gegeben = double.tryParse(val.replaceAll(',', '.')) ?? 0.0;
    setState(() {
      _wechselGeld = gegeben - widget.auftrag.endSummeBrutto;
    });
  }

  Future<void> _abschliessenUndDrucken({bool drucken = false}) async {
    final a = widget.auftrag;
    if (_sigController.isNotEmpty) {
      final Uint8List? bytes = await _sigController.toPngBytes();
      if (bytes != null) {
        a.unterschriftBase64 = base64Encode(bytes);
      }
    }

    a.status = AuftragsStatus.erledigt;
    a.abgeschlossenUm = DateTime.now();

    if (!mounted) return;
    await context.read<TourProvider>().updateAuftrag(a, syncToServer: true);

    if (drucken) {
      await _printBeleg(a);
    }

    if (mounted) {
      Navigator.of(context).popUntil((route) => route.isFirst);
    }
  }

  Future<void> _printBeleg(Auftrag a) async {
    final isRechnung = a.belegTyp == BelegTyp.rechnung;
    final pdf = pw.Document();

    pw.MemoryImage? sigImage;
    if (a.unterschriftBase64 != null) {
      sigImage = pw.MemoryImage(base64Decode(a.unterschriftBase64!));
    }

    pdf.addPage(
      pw.Page(
        pageFormat: PdfPageFormat.roll80,
        build: (pw.Context ctx) {
          return pw.Column(
            crossAxisAlignment: pw.CrossAxisAlignment.start,
            children: [
              pw.Text(
                a.softdrinkOriginal != null
                    ? 'LIEFERBESTAETIGUNG - KEINE RECHNUNG'
                    : isRechnung
                        ? 'RECHNUNG / LIEFERSCHEIN'
                        : 'LIEFERSCHEIN',
                style:
                    pw.TextStyle(fontWeight: pw.FontWeight.bold, fontSize: 14),
              ),
              pw.Text('Beleg-Nr: ${a.auftragId}'),
              if (a.softdrinkOriginal != null)
                pw.Text('Original-Rechnung: ${a.softdrinkOriginal!['re_nr']}'),
              pw.Text('Datum: ${DateTime.now().toString().substring(0, 16)}'),
              pw.Divider(),
              pw.Text(a.kunde.name,
                  style: pw.TextStyle(fontWeight: pw.FontWeight.bold)),
              pw.Text(a.kunde.vollstaendigeAdresse),
              pw.Divider(),
              ...a.belegPositionenMitStorno.map((p) => pw.Padding(
                    padding: const pw.EdgeInsets.symmetric(vertical: 2),
                    child: pw.Row(
                      mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
                      children: [
                        pw.Expanded(
                            child: pw.Text(
                                '${p.isAutoMinusPosition ? p.mengeIst : p.mengeSoll}x ${p.bezeichnung}')),
                        if (isRechnung && a.softdrinkOriginal == null)
                          pw.Text(
                            '${((p.isAutoMinusPosition ? p.mengeIst : p.mengeSoll) * (p.einzelPreisBrutto + p.pfandEinzel)).toStringAsFixed(2)} EUR',
                          ),
                        if (!isRechnung && a.softdrinkOriginal == null)
                          pw.Text(
                            '${((p.isAutoMinusPosition ? p.mengeIst : p.mengeSoll) * p.pfandEinzel).toStringAsFixed(2)} EUR Pfand',
                          ),
                      ],
                    ),
                  )),
              if (a.leergutRueckgabe.isNotEmpty) ...[
                pw.Divider(),
                pw.Text('Rueckpfand / Leergut:',
                    style: pw.TextStyle(fontWeight: pw.FontWeight.bold)),
                ...a.leergutRueckgabe.map((l) => pw.Row(
                      mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
                      children: [
                        pw.Text('${l.menge}x ${l.bezeichnung}'),
                        if (a.softdrinkOriginal == null)
                          pw.Text(
                              '-${(l.menge * l.pfandEinzel).toStringAsFixed(2)} EUR'),
                      ],
                    )),
              ],
              if (a.softdrinkOriginal != null) ...[
                pw.Divider(),
                pw.Text(
                    'Kontrollbetrag: ${a.endSummeBrutto.toStringAsFixed(2)} EUR'),
                pw.Text(
                    'Keine Zahlungsaufforderung. Belegkorrektur in Softdrink2000 erforderlich.'),
              ],
              if (isRechnung && a.softdrinkOriginal == null) ...[
                pw.Divider(),
                pw.Row(
                  mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
                  children: [
                    pw.Text('ENDSUMME:',
                        style: pw.TextStyle(
                            fontWeight: pw.FontWeight.bold, fontSize: 13)),
                    pw.Text(
                      '${a.endSummeBrutto.toStringAsFixed(2)} EUR',
                      style: pw.TextStyle(
                          fontWeight: pw.FontWeight.bold, fontSize: 13),
                    ),
                  ],
                ),
                pw.Text('Zahlungsart: ${a.zahlungsArtIst.name.toUpperCase()}'),
              ],
              if (!isRechnung) ...[
                pw.Divider(),
                pw.Text(
                    'Lieferpfand: ${a.lieferPfandGesamt.toStringAsFixed(2)} EUR'),
                pw.Text(
                    'Rueckpfand: ${a.rueckPfandGesamt.toStringAsFixed(2)} EUR'),
              ],
              if (sigImage != null) ...[
                pw.SizedBox(height: 10),
                pw.Text('Unterschrift Kunde:'),
                pw.Image(sigImage, height: 50),
              ],
            ],
          );
        },
      ),
    );

    await Printing.layoutPdf(onLayout: (_) async => pdf.save());
  }

  @override
  Widget build(BuildContext context) {
    final a = widget.auftrag;
    final isRechnung = a.belegTyp == BelegTyp.rechnung;

    return Scaffold(
      appBar: StatusHeader(title: 'Abschluss · ${a.kunde.name}'),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (a.softdrinkOriginal != null) ...[
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Text(
                    'Kontrollbetrag: ${a.endSummeBrutto.toStringAsFixed(2)} €\n'
                    'Keine Zahlungsaufforderung: Rechnung und Rückgaben müssen '
                    'zuerst in Softdrink2000 geprüft und korrigiert werden.',
                  ),
                ),
              ),
              const SizedBox(height: 16),
            ],
            if (isRechnung && a.softdrinkOriginal == null) ...[
              Card(
                color: Colors.blue.shade50,
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    children: [
                      Text(
                        'Zu zahlende Rundsumme: ${a.endSummeBrutto.toStringAsFixed(2)} €',
                        style: const TextStyle(
                            fontSize: 24, fontWeight: FontWeight.bold),
                      ),
                      const SizedBox(height: 16),
                      const Text(
                        'Zahlungsweise vor Ort wählen / ändern:',
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                      const SizedBox(height: 8),
                      Wrap(
                        alignment: WrapAlignment.center,
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          for (final option in const [
                            (ZahlungsArt.bar, 'BAR'),
                            (ZahlungsArt.rechnung, 'Rechnung'),
                            (ZahlungsArt.ecKarte, 'EC-Karte'),
                            (ZahlungsArt.lastschrift, 'Lastschrift'),
                          ])
                            ChoiceChip(
                              label: Text(option.$2),
                              selected: a.zahlungsArtIst == option.$1,
                              onSelected: (_) =>
                                  setState(() => a.zahlungsArtIst = option.$1),
                            ),
                        ],
                      ),
                      if (a.zahlungsArtIst == ZahlungsArt.bar) ...[
                        const SizedBox(height: 16),
                        Wrap(
                          alignment: WrapAlignment.center,
                          crossAxisAlignment: WrapCrossAlignment.center,
                          spacing: 20,
                          runSpacing: 12,
                          children: [
                            SizedBox(
                              width: 180,
                              child: TextField(
                                controller: _gegebenController,
                                keyboardType:
                                    const TextInputType.numberWithOptions(
                                        decimal: true),
                                decoration: const InputDecoration(
                                  labelText: 'Kunde gibt (€)',
                                  border: OutlineInputBorder(),
                                  filled: true,
                                  fillColor: Colors.white,
                                ),
                                onChanged: _berechneWechselgeld,
                              ),
                            ),
                            Text(
                              'Wechselgeld: ${_wechselGeld > 0 ? _wechselGeld.toStringAsFixed(2) : "0.00"} €',
                              style: const TextStyle(
                                fontSize: 20,
                                fontWeight: FontWeight.bold,
                                color: Colors.green,
                              ),
                            ),
                          ],
                        ),
                      ],
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 16),
            ],
            Wrap(
              crossAxisAlignment: WrapCrossAlignment.center,
              spacing: 12,
              children: [
                const Text('Unterschrift Kunde:',
                    style:
                        TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
                TextButton.icon(
                  onPressed: () => _sigController.clear(),
                  icon: const Icon(Icons.refresh),
                  label: const Text('Unterschrift löschen'),
                ),
              ],
            ),
            Container(
              height: 200,
              decoration: BoxDecoration(
                border: Border.all(color: Colors.grey, width: 2),
                borderRadius: BorderRadius.circular(12),
                color: Colors.white,
              ),
              child: Signature(
                controller: _sigController,
                backgroundColor: Colors.white,
              ),
            ),
            const SizedBox(height: 24),
            LayoutBuilder(
              builder: (context, constraints) {
                final buttonWidth = constraints.maxWidth >= 600
                    ? (constraints.maxWidth - 16) / 2
                    : constraints.maxWidth;
                return Wrap(
                  spacing: 16,
                  runSpacing: 12,
                  children: [
                    SizedBox(
                      width: buttonWidth,
                      height: 60,
                      child: OutlinedButton.icon(
                        onPressed: () =>
                            _abschliessenUndDrucken(drucken: false),
                        icon: const Icon(Icons.save),
                        label: const Text('Nur speichern & abschließen',
                            style: TextStyle(fontSize: 17)),
                      ),
                    ),
                    SizedBox(
                      width: buttonWidth,
                      height: 60,
                      child: ElevatedButton.icon(
                        style: ElevatedButton.styleFrom(
                            backgroundColor: Colors.green.shade700),
                        onPressed: () => _abschliessenUndDrucken(drucken: true),
                        icon: const Icon(Icons.print),
                        label: const Text('Abschließen & Beleg drucken',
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
    );
  }
}
