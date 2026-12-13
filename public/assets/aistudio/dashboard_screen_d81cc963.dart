import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/tour_models.dart';
import '../providers/tour_provider.dart';
import '../services/whatsapp_service.dart';
import '../widgets/maps_navigation.dart';
import '../widgets/status_header.dart';
import 'fahrer_profil_screen.dart';
import 'pfand_admin_screen.dart';

class DashboardScreen extends StatefulWidget {
  const DashboardScreen({super.key});

  @override
  State<DashboardScreen> createState() => _DashboardScreenState();
}

class _DashboardScreenState extends State<DashboardScreen> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final tour = context.read<TourProvider>().aktuelleTour;
      if (tour != null && !tour.abfahrtCheckOk) {
        _showAbfahrtCheckDialog();
      }
    });
  }

  void _showAbfahrtCheckDialog() {
    final kmController = TextEditingController();
    bool ladungOk = false;

    showDialog(
      context: context,
      barrierDismissible: false,
      builder: (ctx) => StatefulBuilder(
        builder: (context, setStateDialog) => AlertDialog(
          title: const Text('Abfahrtskontrolle'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                controller: kmController,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Aktueller Kilometerstand',
                  border: OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 16),
              CheckboxListTile(
                value: ladungOk,
                title: const Text('Fahrzeug & Ladungssicherung geprüft'),
                onChanged: (val) =>
                    setStateDialog(() => ladungOk = val ?? false),
              ),
            ],
          ),
          actions: [
            ElevatedButton(
              onPressed: ladungOk
                  ? () {
                      final km = int.tryParse(kmController.text) ?? 0;
                      context.read<TourProvider>().saveAbfahrtCheck(km);
                      Navigator.of(ctx).pop();
                    }
                  : null,
              child: const Text('Bestätigen & Tour starten'),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<TourProvider>();
    final tour = provider.aktuelleTour!;
    final screenWidth = MediaQuery.sizeOf(context).width;
    final crossAxisCount = screenWidth > 700 ? 3 : 2;
    final tileWidth =
        (screenWidth - 40 - 16 * (crossAxisCount - 1)) / crossAxisCount;
    final tileHeight = screenWidth > 700
        ? tileWidth / 1.4
        : 200 * MediaQuery.textScalerOf(context).scale(20) / 20;
    final offeneCount =
        tour.auftraege.where((a) => a.status != AuftragsStatus.erledigt).length;
    final erledigteCount =
        tour.auftraege.where((a) => a.status == AuftragsStatus.erledigt).length;

    return Scaffold(
      appBar: const StatusHeader(title: 'Übersicht'),
      body: Padding(
        padding: const EdgeInsets.all(20),
        child: GridView.count(
          crossAxisCount: crossAxisCount,
          crossAxisSpacing: 16,
          mainAxisSpacing: 16,
          childAspectRatio: tileWidth / tileHeight,
          children: [
            _buildTile(
              icon: Icons.route,
              title: 'Tour Liste',
              subtitle: '$offeneCount offene Kunden',
              color: Colors.blue.shade700,
              onTap: () => Navigator.pushNamed(context, '/tour_liste'),
            ),
            _buildTile(
              icon: Icons.inventory_2,
              title: 'Ladeliste & Bestand',
              subtitle: 'LKW-Ladung prüfen / anpassen',
              color: Colors.teal.shade700,
              onTap: () => Navigator.pushNamed(context, '/ladeliste'),
            ),
            _buildTile(
              icon: Icons.map,
              title: 'Google Maps',
              subtitle: 'Sortierte Route starten',
              color: Colors.green.shade700,
              onTap: () => startTourNavigation(context, tour.auftraege),
            ),
            _buildTile(
              icon: Icons.check_circle_outline,
              title: 'Fertige Aufträge',
              subtitle: '$erledigteCount erledigt (Nachdruck/PDF)',
              color: Colors.indigo.shade600,
              onTap: () => Navigator.pushNamed(context, '/fertige_auftraege'),
            ),
            _buildTile(
              icon: Icons.chat,
              title: 'WhatsApp',
              subtitle: 'WhatsApp öffnen',
              color: Colors.green.shade600,
              onTap: () async {
                final ok = await WhatsAppService.open();
                if (!ok && context.mounted) {
                  ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
                    content: Text(
                        'WhatsApp konnte nicht geöffnet werden. Bitte prüfen, ob WhatsApp installiert ist.'),
                  ));
                }
              },
            ),
            _buildTile(
              icon: Icons.point_of_sale,
              title: 'Tag abschließen',
              subtitle: tour.softdrinkPfandkatalog == null
                  ? 'Kassensturz (${tour.tagesKasseBar.toStringAsFixed(2)} € Bar)'
                  : 'Kontrollbericht exportieren',
              color: Colors.orange.shade800,
              onTap: () => Navigator.pushNamed(context, '/tagesabschluss'),
            ),
            _buildTile(
              icon: Icons.admin_panel_settings,
              title: 'Pfandverwaltung',
              subtitle: 'Administrator',
              color: Colors.blueGrey.shade700,
              onTap: () => openPfandAdministration(context),
            ),
            _buildTile(
              icon: Icons.manage_accounts,
              title: 'Fahrerprofil',
              subtitle: 'Administrator',
              color: Colors.blueGrey.shade700,
              onTap: () => openFahrerEinstellungen(context),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildTile({
    required IconData icon,
    required String title,
    required String subtitle,
    required Color color,
    required VoidCallback onTap,
  }) {
    return Material(
      color: color,
      borderRadius: BorderRadius.circular(18),
      elevation: 3,
      child: InkWell(
        borderRadius: BorderRadius.circular(18),
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(icon, size: 44, color: Colors.white),
              const SizedBox(height: 12),
              Text(
                title,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: const TextStyle(
                  fontSize: 20,
                  fontWeight: FontWeight.bold,
                  color: Colors.white,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                subtitle,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: const TextStyle(fontSize: 13, color: Colors.white70),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
