import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../services/fahrer_verwaltung_service.dart';
import '../services/database_service.dart';
import 'pfand_admin_screen.dart';

Future<void> openFahrerEinstellungen(BuildContext context) async {
  if (!await requestAdminAccess(context) || !context.mounted) return;
  await Navigator.of(context).push(MaterialPageRoute<void>(
    builder: (_) => const FahrerProfilScreen(),
  ));
}

class FahrerProfilScreen extends StatefulWidget {
  const FahrerProfilScreen({super.key});

  @override
  State<FahrerProfilScreen> createState() => _FahrerProfilScreenState();
}

class _FahrerProfilScreenState extends State<FahrerProfilScreen> {
  final _service = FahrerVerwaltungService();
  final _dbService = DatabaseService.instance;
  late Future<List<FahrerData>> _fahrerFuture;
  String? _error;

  @override
  void initState() {
    super.initState();
    _fahrerFuture = _service.getAlleFahrer();
  }

  Future<void> _addFahrer() async {
    final nummer = TextEditingController();
    final name = TextEditingController();
    final telefon = TextEditingController();
    final pin = TextEditingController();
    final bestaetigung = TextEditingController();

    if (!mounted) return;

    final result = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Neuer Fahrer'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                controller: nummer,
                keyboardType: TextInputType.number,
                inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                decoration: const InputDecoration(
                  labelText: 'Fahrernummer',
                  hintText: 'z.B. 4700',
                ),
              ),
              TextField(
                controller: name,
                decoration: const InputDecoration(labelText: 'Name'),
              ),
              TextField(
                controller: telefon,
                keyboardType: TextInputType.phone,
                decoration: const InputDecoration(labelText: 'Telefonnummer'),
              ),
              TextField(
                controller: pin,
                obscureText: true,
                keyboardType: TextInputType.number,
                inputFormatters: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(4),
                ],
                decoration: const InputDecoration(labelText: 'PIN (4 Ziffern)'),
              ),
              TextField(
                controller: bestaetigung,
                obscureText: true,
                keyboardType: TextInputType.number,
                inputFormatters: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(4),
                ],
                decoration: const InputDecoration(labelText: 'PIN wiederholen'),
              ),
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Abbrechen'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Anlegen'),
          ),
        ],
      ),
    );

    if (result != true || !mounted) return;

    if (pin.text != bestaetigung.text) {
      _showError('Die PINs stimmen nicht überein.');
      return;
    }

    try {
      await _service.addFahrer(
        FahrerData(
          nummer: nummer.text,
          name: name.text,
          telefon: telefon.text,
          erstelltAm: DateTime.now(),
          aktualisiertAm: DateTime.now(),
        ),
        pin.text,
      );

      if (mounted) {
        setState(() {
          _fahrerFuture = _service.getAlleFahrer();
        });
        _showMessage('Fahrer angelegt', Colors.green);
      }
    } catch (e) {
      if (mounted) _showError('$e');
    }
  }

  Future<void> _setzeAlsAktiv(FahrerData fahrer) async {
    final aktiveTour = await _dbService.loadActiveTour();
    
    if (aktiveTour != null && aktiveTour.fahrerNummer != fahrer.nummer) {
      // Bestätige Löschen der alten Tour
      final confirmed = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Tour von anderem Fahrer löschen?'),
          content: Text(
              'Es existiert eine Tour von Fahrer ${aktiveTour.fahrerNummer}. '
              'Diese wird gelöscht wenn Sie zu Fahrer ${fahrer.nummer} wechseln.'),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Abbrechen'),
            ),
            TextButton(
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Wechseln', style: TextStyle(color: Colors.red)),
            ),
          ],
        ),
      );

      if (confirmed != true || !mounted) return;

      // Lösche alte Tour
      await _dbService.clearTour();
    }

    // Speichere als aktiven Fahrer
    if (mounted) {
      _showMessage('Fahrer ${fahrer.name} ist jetzt aktiv', Colors.green);
      if (mounted) Navigator.pop(context);
    }
  }

  void _showError(String message) {
    if (!mounted) return;
    setState(() => _error = message);
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        backgroundColor: Colors.red,
        duration: const Duration(seconds: 3),
      ),
    );
  }

  void _showMessage(String message, Color color) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        backgroundColor: color,
        duration: const Duration(seconds: 2),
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
                  Container(
                    color: Colors.red.shade50,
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
                                trailing: ElevatedButton(
                                  onPressed: () => _setzeAlsAktiv(f),
                                  child: const Text('Aktivieren'),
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
