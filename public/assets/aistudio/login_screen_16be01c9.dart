import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'package:provider/provider.dart';
import '../providers/tour_provider.dart';
import 'fahrer_profil_screen.dart';
import 'pfand_admin_screen.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final TextEditingController _nrController = TextEditingController();
  final TextEditingController _pinController = TextEditingController();
  String? _lastErrorMessage;

  @override
  void dispose() {
    _nrController.dispose();
    _pinController.dispose();
    super.dispose();
  }

  void _startLogin() async {
    if (_nrController.text.trim().isEmpty) return;
    
    final provider = context.read<TourProvider>();
    await provider.loginAndLoadTour(_nrController.text, _pinController.text);
  }

  void _showOtherDriverDialog(String otherDriverNumber) {
    showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Tour von anderem Fahrer löschen?'),
        content: Text(
          'Es existiert eine Tour von Fahrer $otherDriverNumber.\n\n'
          'Diese wird gelöscht wenn Sie sich als Fahrer ${_nrController.text} anmelden.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Abbrechen'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Tour löschen & anmelden', style: TextStyle(color: Colors.red)),
          ),
        ],
      ),
    ).then((confirmed) async {
      if (confirmed == true && mounted) {
        final provider = context.read<TourProvider>();
        await provider.loginWithClearOldTour(_nrController.text, _pinController.text);
      }
    });
  }

  void _openQrScanner() {
    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Fahrerausweis / QR-Code scannen'),
        content: SizedBox(
          width: 400,
          height: 300,
          child: MobileScanner(
            onDetect: (capture) {
              final barcodes = capture.barcodes;
              if (barcodes.isNotEmpty && barcodes.first.rawValue != null) {
                _nrController.text = barcodes.first.rawValue!;
                Navigator.of(ctx).pop();
                if (_pinController.text.length == 4) _startLogin();
              }
            },
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Abbrechen'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<TourProvider>();

    // Prüfe ob neuer "other_driver:" Fehler angezeigt wird und zeige Dialog
    if (provider.errorMessage?.startsWith('other_driver:') == true &&
        provider.errorMessage != _lastErrorMessage) {
      _lastErrorMessage = provider.errorMessage;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted && provider.errorMessage?.startsWith('other_driver:') == true) {
          final otherDriverNumber = provider.errorMessage!.split(':')[1];
          _showOtherDriverDialog(otherDriverNumber);
        }
      });
    }

    return Scaffold(
      body: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: Container(
            constraints: const BoxConstraints(maxWidth: 480),
            padding: const EdgeInsets.all(32),
            decoration: BoxDecoration(
              color: Theme.of(context).cardColor,
              borderRadius: BorderRadius.circular(20),
              boxShadow: const [
                BoxShadow(blurRadius: 16, color: Colors.black12)
              ],
            ),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const Icon(Icons.local_shipping, size: 64, color: Colors.blue),
                const SizedBox(height: 16),
                const Text(
                  'Getränke-Zustellung',
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 26, fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 8),
                const Text(
                  'Bitte mit deiner Fahrernummer und PIN anmelden',
                  textAlign: TextAlign.center,
                  style: TextStyle(color: Colors.grey),
                ),
                const SizedBox(height: 24),
                TextField(
                  controller: _nrController,
                  keyboardType: TextInputType.number,
                  style: const TextStyle(
                      fontSize: 22, fontWeight: FontWeight.bold),
                  decoration: InputDecoration(
                    labelText: 'Fahrernummer',
                    prefixIcon: const Icon(Icons.badge, size: 28),
                    suffixIcon: IconButton(
                      icon: const Icon(Icons.qr_code_scanner, size: 28),
                      tooltip: 'QR-Code scannen',
                      onPressed: _openQrScanner,
                    ),
                    border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(12)),
                  ),
                  onSubmitted: (_) => _startLogin(),
                ),
                TextField(
                  controller: _pinController,
                  obscureText: true,
                  keyboardType: TextInputType.number,
                  inputFormatters: [
                    FilteringTextInputFormatter.digitsOnly,
                    LengthLimitingTextInputFormatter(4),
                  ],
                  decoration: const InputDecoration(labelText: 'Fahrer-PIN'),
                  onSubmitted: (_) => _startLogin(),
                ),
                if (provider.errorMessage != null) ...[
                  const SizedBox(height: 12),
                  Text(
                    provider.errorMessage!,
                    style: const TextStyle(color: Colors.red),
                  ),
                ],
                const SizedBox(height: 20),
                SizedBox(
                  height: 58,
                  child: ElevatedButton.icon(
                    onPressed: provider.isLoading ? null : _startLogin,
                    icon: provider.isLoading
                        ? const CircularProgressIndicator(color: Colors.white)
                        : const Icon(Icons.login, size: 26),
                    label: const Text(
                      'Tour abrufen & starten',
                      style: TextStyle(fontSize: 18),
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                OutlinedButton.icon(
                  onPressed: provider.isLoading
                      ? null
                      : () => provider.importFromFile(
                          _nrController.text, _pinController.text),
                  icon: const Icon(Icons.folder_open),
                  label: const Text('Offline-Datei importieren (JSON)'),
                ),
                const SizedBox(height: 12),
                OutlinedButton.icon(
                  onPressed: provider.isLoading
                      ? null
                      : () => openFahrerEinstellungen(context),
                  icon: const Icon(Icons.manage_accounts),
                  label: const Text('Fahrerprofil (Administrator)'),
                ),
                const SizedBox(height: 12),
                OutlinedButton.icon(
                  onPressed: () => openPfandAdministration(context),
                  icon: const Icon(Icons.admin_panel_settings),
                  label: const Text('Pfandverwaltung (Administrator)'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
