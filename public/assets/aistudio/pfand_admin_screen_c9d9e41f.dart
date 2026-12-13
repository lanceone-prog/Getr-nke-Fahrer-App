import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:sqflite/sqflite.dart';
import '../models/pfand_katalog.dart';
import '../providers/pfand_provider.dart';
import '../services/password_service.dart';
import '../services/pfand_import_service.dart';

Future<void> openPfandAdministration(BuildContext context) async {
  if (!await requestAdminAccess(context) || !context.mounted) return;
  await Navigator.of(context).push(MaterialPageRoute<void>(
    builder: (_) => const PfandAdminScreen(),
  ));
}

Future<bool> requestAdminAccess(BuildContext context) async {
  final provider = context.read<PfandProvider>();
  try {
    final setup = !await provider.hasAdmin();
    if (!context.mounted) return false;
    final authorized = await showDialog<bool>(
      context: context,
      builder: (_) => _AdminDialog(provider: provider, setup: setup),
    );
    return authorized == true && context.mounted;
  } on Exception catch (error) {
    if (context.mounted) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: Text('Administrator-Zugang nicht verfügbar: $error')));
    }
    return false;
  }
}

class _AdminDialog extends StatefulWidget {
  final PfandProvider provider;
  final bool setup;

  const _AdminDialog({required this.provider, required this.setup});

  @override
  State<_AdminDialog> createState() => _AdminDialogState();
}

class _AdminDialogState extends State<_AdminDialog> {
  final _password = TextEditingController();
  final _confirm = TextEditingController();
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _password.dispose();
    _confirm.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final password = _password.text;
    if (widget.setup && password.length < PasswordService.minimumLength) {
      setState(() => _error = 'Das Passwort muss mindestens 8 Zeichen haben.');
      return;
    }
    if (widget.setup && password != _confirm.text) {
      setState(() => _error = 'Die Passwörter stimmen nicht überein.');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      if (widget.setup) {
        await widget.provider.createAdmin(password);
      } else if (!await widget.provider.verifyAdmin(password)) {
        if (mounted) setState(() => _error = 'Das Passwort ist falsch.');
        return;
      }
      if (mounted) Navigator.pop(context, true);
    } on Exception catch (error) {
      if (mounted) setState(() => _error = 'Anmeldung fehlgeschlagen: $error');
    } on StateError catch (error) {
      if (mounted) setState(() => _error = 'Anmeldung fehlgeschlagen: $error');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: Text(widget.setup
            ? 'Administrator-Passwort einrichten'
            : 'Administrator-Anmeldung'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (widget.setup)
                const Text(
                    'Dieses Passwort schützt die lokalen Verwaltungseinstellungen.'),
              TextField(
                controller: _password,
                obscureText: true,
                enabled: !_busy,
                decoration: const InputDecoration(labelText: 'Passwort'),
              ),
              if (widget.setup)
                TextField(
                  controller: _confirm,
                  obscureText: true,
                  enabled: !_busy,
                  decoration:
                      const InputDecoration(labelText: 'Passwort wiederholen'),
                ),
              if (_error != null)
                Text(_error!, style: TextStyle(color: Colors.red.shade800)),
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: _busy ? null : () => Navigator.pop(context, false),
            child: const Text('Abbrechen'),
          ),
          ElevatedButton(
            onPressed: _busy ? null : _submit,
            child: Text(_busy ? 'Bitte warten…' : 'Weiter'),
          ),
        ],
      );
}

class PfandAdminScreen extends StatelessWidget {
  const PfandAdminScreen({super.key});

  Future<void> _import(BuildContext context) async {
    try {
      final artikel = await PfandImportService().waehleDatei();
      if (artikel == null || !context.mounted) return;
      final confirm = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Pfandkatalog ersetzen?'),
          content: Text(
              '${artikel.length} Artikel aus Softdrink2000 ersetzen den gesamten '
              'lokalen Pfandkatalog einschließlich manueller Änderungen. '
              'Bereits erfasste Rückgaben bleiben erhalten.'),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Abbrechen'),
            ),
            ElevatedButton(
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Katalog ersetzen'),
            ),
          ],
        ),
      );
      if (confirm != true || !context.mounted) return;
      await context.read<PfandProvider>().ersetzeKatalog(artikel);
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(
            content: Text('${artikel.length} Pfandartikel importiert.')));
      }
    } on Exception catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(content: Text('Pfandimport fehlgeschlagen: $error')));
      }
    } on StateError catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(content: Text('Pfandimport fehlgeschlagen: $error')));
      }
    }
  }

  Future<void> _edit(BuildContext context, [PfandArtikel? artikel]) async {
    final result = await showDialog<PfandArtikel>(
      context: context,
      builder: (_) => _PfandEditDialog(artikel: artikel),
    );
    if (result == null || !context.mounted) return;
    try {
      await context.read<PfandProvider>().save(result, neu: artikel == null);
    } on DatabaseException catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(
            content:
                Text('Pfandartikel konnte nicht gespeichert werden: $error')));
      }
    } on StateError catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text('$error')));
      }
    }
  }

  Future<void> _delete(BuildContext context, PfandArtikel artikel) async {
    final confirm = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Pfandartikel löschen?'),
        content: Text('${artikel.nummer} – ${artikel.bezeichnung}'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Abbrechen')),
          TextButton(
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Löschen')),
        ],
      ),
    );
    if (confirm != true || !context.mounted) return;
    try {
      await context.read<PfandProvider>().delete(artikel.nummer);
    } on DatabaseException catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(content: Text('Löschen fehlgeschlagen: $error')));
      }
    } on StateError catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text('$error')));
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final pfand = context.watch<PfandProvider>();
    return Scaffold(
      appBar: AppBar(
        title: const Text('Pfandartikel verwalten'),
        actions: [
          IconButton(
            tooltip: 'Softdrink2000-Pfandkatalog importieren',
            onPressed: pfand.isLoading ? null : () => _import(context),
            icon: const Icon(Icons.file_upload_outlined),
          ),
        ],
      ),
      floatingActionButton: FloatingActionButton(
        onPressed: pfand.isLoading ? null : () => _edit(context),
        tooltip: 'Pfandartikel hinzufügen',
        child: const Icon(Icons.add),
      ),
      body: pfand.isLoading
          ? const Center(child: CircularProgressIndicator())
          : pfand.error != null
              ? Center(child: Text(pfand.error!))
              : ListView.builder(
                  itemCount: pfand.artikel.length,
                  itemBuilder: (context, index) {
                    final artikel = pfand.artikel[index];
                    return ListTile(
                      title: Text(artikel.bezeichnung),
                      subtitle: Text(
                          'Nr.: ${artikel.nummer} · ${artikel.pfand.toStringAsFixed(2).replaceAll('.', ',')} €'),
                      onTap: () => _edit(context, artikel),
                      trailing: IconButton(
                        tooltip: '${artikel.nummer} löschen',
                        onPressed: () => _delete(context, artikel),
                        icon: const Icon(Icons.delete_outline),
                      ),
                    );
                  },
                ),
    );
  }
}

class _PfandEditDialog extends StatefulWidget {
  final PfandArtikel? artikel;
  const _PfandEditDialog({this.artikel});

  @override
  State<_PfandEditDialog> createState() => _PfandEditDialogState();
}

class _PfandEditDialogState extends State<_PfandEditDialog> {
  final _form = GlobalKey<FormState>();
  late final TextEditingController _nummer;
  late final TextEditingController _name;
  late final TextEditingController _preis;

  @override
  void initState() {
    super.initState();
    _nummer = TextEditingController(text: widget.artikel?.nummer ?? '');
    _name = TextEditingController(text: widget.artikel?.bezeichnung ?? '');
    _preis = TextEditingController(
        text: widget.artikel?.pfand.toStringAsFixed(2).replaceAll('.', ',') ??
            '');
  }

  @override
  void dispose() {
    _nummer.dispose();
    _name.dispose();
    _preis.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: Text(widget.artikel == null
            ? 'Pfandartikel hinzufügen'
            : 'Pfandartikel bearbeiten'),
        content: SingleChildScrollView(
          child: Form(
            key: _form,
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              TextFormField(
                controller: _nummer,
                enabled: widget.artikel == null,
                decoration: const InputDecoration(labelText: 'Pfandnummer'),
                validator: (value) => value == null || value.trim().isEmpty
                    ? 'Bitte Pfandnummer eingeben.'
                    : null,
              ),
              TextFormField(
                controller: _name,
                decoration: const InputDecoration(labelText: 'Bezeichnung'),
                validator: (value) => value == null || value.trim().isEmpty
                    ? 'Bitte Bezeichnung eingeben.'
                    : null,
              ),
              TextFormField(
                controller: _preis,
                keyboardType:
                    const TextInputType.numberWithOptions(decimal: true),
                decoration:
                    const InputDecoration(labelText: 'Pfandwert in Euro'),
                validator: (value) => RegExp(r'^\d{1,7}([.,]\d{1,2})?$')
                        .hasMatch(value?.trim() ?? '')
                    ? null
                    : 'Bitte einen gültigen Pfandwert eingeben.',
              ),
            ]),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Abbrechen'),
          ),
          ElevatedButton(
            onPressed: () {
              if (!_form.currentState!.validate()) return;
              Navigator.pop(
                  context,
                  PfandArtikel(_nummer.text.trim(), _name.text.trim(),
                      double.parse(_preis.text.trim().replaceAll(',', '.'))));
            },
            child: const Text('Speichern'),
          ),
        ],
      );
}
