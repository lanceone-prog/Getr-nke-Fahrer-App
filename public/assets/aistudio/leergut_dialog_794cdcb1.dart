import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../models/pfand_katalog.dart';
import '../models/tour_models.dart';

class LeergutDialog extends StatefulWidget {
  final Auftrag auftrag;
  final List<PfandArtikel> katalog;
  const LeergutDialog(
      {super.key, required this.auftrag, required this.katalog});

  @override
  State<LeergutDialog> createState() => _LeergutDialogState();
}

class _LeergutDialogState extends State<LeergutDialog> {
  late final List<PfandArtikel> _artikel;
  late final Map<String, int> _mengen;
  String _filter = '';

  @override
  void initState() {
    super.initState();
    final existing = {
      for (final position in widget.auftrag.leergutRueckgabe)
        position.gebindeId: position,
    };
    _artikel = [
      for (final artikel in widget.katalog)
        if (existing.containsKey(artikel.nummer))
          PfandArtikel(
            artikel.nummer,
            existing[artikel.nummer]!.bezeichnung,
            existing[artikel.nummer]!.pfandEinzel,
          )
        else
          artikel,
      for (final position in widget.auftrag.leergutRueckgabe)
        if (!widget.katalog
            .any((artikel) => artikel.nummer == position.gebindeId))
          PfandArtikel(
              position.gebindeId, position.bezeichnung, position.pfandEinzel),
    ];
    _mengen = {
      for (final position in widget.auftrag.leergutRueckgabe)
        position.gebindeId: position.menge,
    };
  }

  int get _kontrollzahl => _mengen.values.fold(0, (sum, menge) => sum + menge);

  double get _rueckpfand => _artikel.fold(0,
      (sum, artikel) => sum + (_mengen[artikel.nummer] ?? 0) * artikel.pfand);

  void _changeMenge(String nummer, int delta) {
    setState(() {
      final menge = (_mengen[nummer] ?? 0) + delta;
      final max = widget.auftrag.softdrinkOriginal == null ? null : 100000;
      _mengen[nummer] = menge < 0
          ? 0
          : max != null && menge > max
              ? max
              : menge;
    });
  }

  Future<void> _mengeEingeben(PfandArtikel artikel) async {
    final menge = await showDialog<int>(
      context: context,
      builder: (context) => _MengeDialog(
        artikel: artikel,
        menge: _mengen[artikel.nummer] ?? 0,
        maxMenge: widget.auftrag.softdrinkOriginal == null ? null : 100000,
      ),
    );
    if (menge != null && mounted) {
      setState(() => _mengen[artikel.nummer] = menge);
    }
  }

  void _uebernehmen() {
    widget.auftrag.leergutRueckgabe = [
      for (final artikel in _artikel)
        if ((_mengen[artikel.nummer] ?? 0) > 0)
          LeergutPosition(
            gebindeId: artikel.nummer,
            bezeichnung: artikel.bezeichnung,
            menge: _mengen[artikel.nummer]!,
            pfandEinzel: artikel.pfand,
          ),
    ];
    Navigator.of(context).pop();
  }

  @override
  Widget build(BuildContext context) {
    final isRechnung = widget.auftrag.belegTyp == BelegTyp.rechnung;
    final query = _filter.trim().toLowerCase();
    final gefiltert = _artikel
        .where((artikel) =>
            artikel.nummer.toLowerCase().contains(query) ||
            artikel.bezeichnung.toLowerCase().contains(query))
        .toList();

    return Dialog(
      insetPadding: const EdgeInsets.symmetric(horizontal: 12, vertical: 24),
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 700),
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
              child: Row(
                children: [
                  const Icon(Icons.recycling, color: Colors.teal),
                  const SizedBox(width: 8),
                  const Expanded(
                    child: Text('Leergut / Rückpfand erfassen',
                        style: TextStyle(
                            fontSize: 20, fontWeight: FontWeight.bold)),
                  ),
                  IconButton(
                    tooltip: 'Abbrechen',
                    onPressed: () => Navigator.pop(context),
                    icon: const Icon(Icons.close),
                  ),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: TextField(
                decoration: const InputDecoration(
                  labelText: 'Pfandartikel filtern (Bezeichnung oder Nr.)',
                  prefixIcon: Icon(Icons.search),
                  border: OutlineInputBorder(),
                  isDense: true,
                ),
                onChanged: (value) => setState(() => _filter = value),
              ),
            ),
            const SizedBox(height: 8),
            Expanded(
              child: gefiltert.isEmpty
                  ? const Center(child: Text('Keine passenden Pfandartikel.'))
                  : ListView.separated(
                      itemCount: gefiltert.length,
                      separatorBuilder: (_, __) => const Divider(height: 1),
                      itemBuilder: (context, index) {
                        final artikel = gefiltert[index];
                        final menge = _mengen[artikel.nummer] ?? 0;
                        return Container(
                          color: menge > 0 ? Colors.teal.shade50 : null,
                          padding: const EdgeInsets.symmetric(
                              horizontal: 8, vertical: 6),
                          child: Row(
                            children: [
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(artikel.bezeichnung,
                                        style: const TextStyle(
                                            fontWeight: FontWeight.bold)),
                                    Text(
                                      'Nr.: ${artikel.nummer}${isRechnung ? ' | Pfand: ${artikel.pfand.toStringAsFixed(2).replaceAll('.', ',')} €' : ''}',
                                    ),
                                  ],
                                ),
                              ),
                              IconButton(
                                tooltip: '${artikel.nummer} verringern',
                                onPressed: menge > 0
                                    ? () => _changeMenge(artikel.nummer, -1)
                                    : null,
                                icon: const Icon(Icons.remove_circle_outline),
                                color: Colors.red.shade700,
                              ),
                              InkWell(
                                onTap: () => _mengeEingeben(artikel),
                                child: Container(
                                  width: 48,
                                  padding:
                                      const EdgeInsets.symmetric(vertical: 8),
                                  decoration: BoxDecoration(
                                    color: menge > 0
                                        ? Colors.teal.shade700
                                        : Colors.grey.shade200,
                                    borderRadius: BorderRadius.circular(8),
                                  ),
                                  child: Text('$menge',
                                      textAlign: TextAlign.center,
                                      style: TextStyle(
                                        fontSize: 18,
                                        fontWeight: FontWeight.bold,
                                        color: menge > 0
                                            ? Colors.white
                                            : Colors.black87,
                                      )),
                                ),
                              ),
                              IconButton(
                                tooltip: '${artikel.nummer} erhöhen',
                                onPressed: () =>
                                    _changeMenge(artikel.nummer, 1),
                                icon: const Icon(Icons.add_circle_outline),
                                color: Colors.green.shade700,
                              ),
                            ],
                          ),
                        );
                      },
                    ),
            ),
            Padding(
              padding: const EdgeInsets.all(12),
              child: Wrap(
                spacing: 12,
                runSpacing: 8,
                alignment: WrapAlignment.spaceBetween,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text('Kontrollzahl: $_kontrollzahl Stk.'),
                      if (isRechnung)
                        Text(
                          '${widget.auftrag.softdrinkOriginal == null ? 'Rückpfand' : 'Katalogwert vor Steuerbehandlung'}: ${_rueckpfand.toStringAsFixed(2).replaceAll('.', ',')} €',
                          style: const TextStyle(fontWeight: FontWeight.bold),
                        ),
                    ],
                  ),
                  ElevatedButton.icon(
                    style: ElevatedButton.styleFrom(
                        backgroundColor: Colors.teal,
                        foregroundColor: Colors.white),
                    onPressed: _uebernehmen,
                    icon: const Icon(Icons.check),
                    label: const Text('In Auftrag übernehmen'),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _MengeDialog extends StatefulWidget {
  final PfandArtikel artikel;
  final int menge;
  final int? maxMenge;

  const _MengeDialog(
      {required this.artikel, required this.menge, this.maxMenge});

  @override
  State<_MengeDialog> createState() => _MengeDialogState();
}

class _MengeDialogState extends State<_MengeDialog> {
  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _controller;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(text: '${widget.menge}');
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: Text('Menge: ${widget.artikel.bezeichnung}'),
        content: Form(
          key: _formKey,
          child: TextFormField(
            controller: _controller,
            autofocus: true,
            keyboardType: TextInputType.number,
            inputFormatters: [FilteringTextInputFormatter.digitsOnly],
            decoration: const InputDecoration(labelText: 'Anzahl'),
            validator: (value) {
              final menge = int.tryParse(value ?? '');
              if (menge == null ||
                  (widget.maxMenge != null && menge > widget.maxMenge!)) {
                return widget.maxMenge == null
                    ? 'Bitte eine gültige Anzahl eingeben.'
                    : 'Bitte eine Anzahl bis ${widget.maxMenge} eingeben.';
              }
              return null;
            },
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Abbrechen'),
          ),
          for (final delta in [5, 10])
            TextButton(
              onPressed: () {
                final current = int.tryParse(_controller.text);
                if (current != null) _controller.text = '${current + delta}';
              },
              child: Text('+$delta'),
            ),
          TextButton(
            onPressed: () {
              if (_formKey.currentState!.validate()) {
                Navigator.pop(context, int.parse(_controller.text));
              }
            },
            child: const Text('Übernehmen'),
          ),
        ],
      );
}
