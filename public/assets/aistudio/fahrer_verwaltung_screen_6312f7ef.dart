import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../services/fahrer_verwaltung_service.dart';
import 'pfand_admin_screen.dart';

Future<void> openFahrerVerwaltung(BuildContext context) async {
  if (!await requestAdminAccess(context) || !context.mounted) return;
  await Navigator.of(context).push(MaterialPageRoute<void>(
    builder: (_) => const FahrerVerwaltungScreen(),
  ));
}

class FahrerVerwaltungScreen extends StatefulWidget {
  const FahrerVerwaltungScreen({super.key});

  @override
  State<FahrerVerwaltungScreen> createState() => _FahrerVerwaltungScreenState();
}

class _FahrerVerwaltungScreenState extends State<FahrerVerwaltungScreen> {
  final _service = FahrerVerwaltungService();
  late Future<List<FahrerData>> _fahrerFuture;
  String? _error;

  @override
  void initState() {
    super.initState();
    _fahrerFuture = _service.getAlleFahrer();
  }

  Future<void> _addFahrer() async {
    final result = await showDialog<Map<String, String>>(
      context: context,
      builder: (context) => const _AddFahrerDialog(),
    );

    if (result == null || !mounted) return;

    setState(() => _error = null);

    try {
      await _service.addFahrer(
        FahrerData(
          nummer: result['nummer']!,
          name: result['name']!,
          telefon: result['telefon']!,
          erstelltAm: DateTime.now(),
          aktualisiertAm: DateTime.now(),
        ),
        result['pin']!,
      );

      if (mounted) {
        setState(() {
          _fahrerFuture = _service.getAlleFahrer();
        });
        _showSnackBar('Fahrer ${result['nummer']} angelegt', Colors.green);
      }
    } catch (e) {
      if (mounted) {
        setState(() => _error = 'Fehler: $e');
        _showSnackBar('Fehler: $e', Colors.red);
      }
    }
  }

  Future<void> _editFahrer(FahrerData fahrer) async {
    final result = await showDialog<Map<String, String>>(
      context: context,
      builder: (context) => _EditFahrerDialog(fahrer: fahrer),
    );

    if (result == null || !mounted) return;

    setState(() => _error = null);

    try {
      await _service.updateFahrer(
        fahrer.id!,
        FahrerData(
          nummer: result['nummer']!,
          name: result['name']!,
          telefon: result['telefon']!,
          erstelltAm: fahrer.erstelltAm,
          aktualisiertAm: DateTime.now(),
        ),
        newPin: result['pin']?.isNotEmpty ?? false ? result['pin'] : null,
      );

      if (mounted) {
        setState(() {
          _fahrerFuture = _service.getAlleFahrer();
        });
        _showSnackBar('Fahrer aktualisiert', Colors.green);
      }
    } catch (e) {
      if (mounted) {
        setState(() => _error = 'Fehler: $e');
        _showSnackBar('Fehler: $e', Colors.red);
      }
    }
  }

  Future<void> _deleteFahrer(FahrerData fahrer) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Fahrer löschen?'),
        content: Text(
            'Fahrer "${fahrer.name}" (${fahrer.nummer}) und alle zugehörigen Touren werden gelöscht.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Abbrechen')),
          TextButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Löschen', style: TextStyle(color: Colors.red)),
          ),
        ],
      ),
    );

    if (confirmed != true || !mounted) return;

    setState(() => _error = null);

    try {
      await _service.deleteFahrer(fahrer.id!);

      if (mounted) {
        setState(() {
          _fahrerFuture = _service.getAlleFahrer();
        });
        _showSnackBar(
            'Fahrer ${fahrer.nummer} gelöscht', Colors.orange);
      }
    } catch (e) {
      if (mounted) {
        setState(() => _error = 'Fehler: $e');
        _showSnackBar('Fehler: $e', Colors.red);
      }
    }
  }

  void _showSnackBar(String message, Color backgroundColor) {
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        backgroundColor: backgroundColor,
        duration: const Duration(seconds: 3),
      ),
    );
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Fahrer-Verwaltung')),
        body: FutureBuilder<List<FahrerData>>(
          future: _fahrerFuture,
          builder: (context, snapshot) {
            if (snapshot.connectionState == ConnectionState.waiting) {
              return const Center(child: CircularProgressIndicator());
            }

            if (snapshot.hasError) {
              return Center(
                child: Text('Fehler: ${snapshot.error}'),
              );
            }

            final fahrer = snapshot.data ?? [];

            return Column(
              children: [
                if (_error != null)
                  Padding(
                    padding: const EdgeInsets.all(16),
                    child: Text(
                      _error!,
                      style: TextStyle(color: Colors.red.shade800),
                    ),
                  ),
                Expanded(
                  child: fahrer.isEmpty
                      ? Center(
                          child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Icon(Icons.person_off,
                                  size: 48,
                                  color: Colors.grey.shade400),
                              const SizedBox(height: 16),
                              Text(
                                'Keine Fahrer angelegt',
                                style: Theme.of(context).textTheme.bodyLarge,
                              ),
                              const SizedBox(height: 8),
                              const Text(
                                'Legen Sie einen Fahrer an, um zu beginnen.',
                                textAlign: TextAlign.center,
                                style: TextStyle(color: Colors.grey),
                              ),
                            ],
                          ),
                        )
                      : ListView.builder(
                          itemCount: fahrer.length,
                          itemBuilder: (context, index) {
                            final f = fahrer[index];
                            return Card(
                              margin: const EdgeInsets.all(8),
                              child: ListTile(
                                title: Text('${f.name} (${f.nummer})'),
                                subtitle: Text('Tel: ${f.telefon}'),
                                trailing: PopupMenuButton(
                                  itemBuilder: (context) => [
                                    PopupMenuItem(
                                      onTap: () => _editFahrer(f),
                                      child: const Text('Bearbeiten'),
                                    ),
                                    PopupMenuItem(
                                      onTap: () => _deleteFahrer(f),
                                      child: const Text('Löschen',
                                          style:
                                              TextStyle(color: Colors.red)),
                                    ),
                                  ],
                                ),
                              ),
                            );
                          },
                        ),
                ),
              ],
            );
          },
        ),
        floatingActionButton: FloatingActionButton.extended(
          onPressed: _addFahrer,
          label: const Text('Neuer Fahrer'),
          icon: const Icon(Icons.add),
        ),
      );
}

class _AddFahrerDialog extends StatefulWidget {
  const _AddFahrerDialog();

  @override
  State<_AddFahrerDialog> createState() => _AddFahrerDialogState();
}

class _AddFahrerDialogState extends State<_AddFahrerDialog> {
  final _nummer = TextEditingController();
  final _name = TextEditingController();
  final _telefon = TextEditingController();
  final _pin = TextEditingController();
  final _bestaetigung = TextEditingController();
  String? _error;

  @override
  void dispose() {
    _nummer.dispose();
    _name.dispose();
    _telefon.dispose();
    _pin.dispose();
    _bestaetigung.dispose();
    super.dispose();
  }

  void _submit() {
    if (_nummer.text.trim().isEmpty) {
      setState(() => _error = 'Fahrernummer erforderlich');
      return;
    }
    if (_name.text.trim().isEmpty) {
      setState(() => _error = 'Name erforderlich');
      return;
    }
    if (!RegExp(r'^\d{4}$').hasMatch(_pin.text)) {
      setState(() => _error = 'PIN muss genau 4 Ziffern haben');
      return;
    }
    if (_pin.text != _bestaetigung.text) {
      setState(() => _error = 'PINs stimmen nicht überein');
      return;
    }

    Navigator.pop(context, {
      'nummer': _nummer.text.trim(),
      'name': _name.text.trim(),
      'telefon': _telefon.text.trim(),
      'pin': _pin.text,
    });
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: const Text('Neuer Fahrer'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                controller: _nummer,
                keyboardType: TextInputType.number,
                inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                decoration: const InputDecoration(
                  labelText: 'Fahrernummer',
                  hintText: 'z.B. 4700',
                ),
              ),
              TextField(
                controller: _name,
                decoration: const InputDecoration(labelText: 'Name'),
              ),
              TextField(
                controller: _telefon,
                keyboardType: TextInputType.phone,
                decoration: const InputDecoration(labelText: 'Telefonnummer'),
              ),
              TextField(
                controller: _pin,
                obscureText: true,
                keyboardType: TextInputType.number,
                inputFormatters: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(4),
                ],
                decoration: const InputDecoration(labelText: 'PIN (4 Ziffern)'),
              ),
              TextField(
                controller: _bestaetigung,
                obscureText: true,
                keyboardType: TextInputType.number,
                inputFormatters: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(4),
                ],
                decoration: const InputDecoration(labelText: 'PIN wiederholen'),
              ),
              if (_error != null)
                Padding(
                  padding: const EdgeInsets.only(top: 16),
                  child: Text(
                    _error!,
                    style: TextStyle(color: Colors.red.shade800),
                  ),
                ),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Abbrechen')),
          TextButton(onPressed: _submit, child: const Text('Anlegen')),
        ],
      );
}

class _EditFahrerDialog extends StatefulWidget {
  final FahrerData fahrer;

  const _EditFahrerDialog({required this.fahrer});

  @override
  State<_EditFahrerDialog> createState() => _EditFahrerDialogState();
}

class _EditFahrerDialogState extends State<_EditFahrerDialog> {
  late TextEditingController _nummer;
  late TextEditingController _name;
  late TextEditingController _telefon;
  final _pin = TextEditingController();
  final _bestaetigung = TextEditingController();
  String? _error;

  @override
  void initState() {
    super.initState();
    _nummer = TextEditingController(text: widget.fahrer.nummer);
    _name = TextEditingController(text: widget.fahrer.name);
    _telefon = TextEditingController(text: widget.fahrer.telefon);
  }

  @override
  void dispose() {
    _nummer.dispose();
    _name.dispose();
    _telefon.dispose();
    _pin.dispose();
    _bestaetigung.dispose();
    super.dispose();
  }

  void _submit() {
    if (_nummer.text.trim().isEmpty) {
      setState(() => _error = 'Fahrernummer erforderlich');
      return;
    }
    if (_name.text.trim().isEmpty) {
      setState(() => _error = 'Name erforderlich');
      return;
    }

    // PIN ist optional (leeres Feld = nicht ändern)
    if (_pin.text.isNotEmpty || _bestaetigung.text.isNotEmpty) {
      if (!RegExp(r'^\d{4}$').hasMatch(_pin.text)) {
        setState(() => _error = 'PIN muss genau 4 Ziffern haben');
        return;
      }
      if (_pin.text != _bestaetigung.text) {
        setState(() => _error = 'PINs stimmen nicht überein');
        return;
      }
    }

    Navigator.pop(context, {
      'nummer': _nummer.text.trim(),
      'name': _name.text.trim(),
      'telefon': _telefon.text.trim(),
      'pin': _pin.text,
    });
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: const Text('Fahrer bearbeiten'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                controller: _nummer,
                keyboardType: TextInputType.number,
                inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                decoration: const InputDecoration(labelText: 'Fahrernummer'),
              ),
              TextField(
                controller: _name,
                decoration: const InputDecoration(labelText: 'Name'),
              ),
              TextField(
                controller: _telefon,
                keyboardType: TextInputType.phone,
                decoration: const InputDecoration(labelText: 'Telefonnummer'),
              ),
              const Padding(
                padding: EdgeInsets.only(top: 16),
                child: Text(
                  'PIN ändern (optional - leer lassen zum Beibehalten)',
                  style: TextStyle(fontSize: 12, color: Colors.grey),
                ),
              ),
              TextField(
                controller: _pin,
                obscureText: true,
                keyboardType: TextInputType.number,
                inputFormatters: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(4),
                ],
                decoration: const InputDecoration(labelText: 'Neue PIN (optional)'),
              ),
              TextField(
                controller: _bestaetigung,
                obscureText: true,
                keyboardType: TextInputType.number,
                inputFormatters: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(4),
                ],
                decoration: const InputDecoration(labelText: 'PIN wiederholen'),
              ),
              if (_error != null)
                Padding(
                  padding: const EdgeInsets.only(top: 16),
                  child: Text(
                    _error!,
                    style: TextStyle(color: Colors.red.shade800),
                  ),
                ),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Abbrechen')),
          TextButton(onPressed: _submit, child: const Text('Speichern')),
        ],
      );
}
