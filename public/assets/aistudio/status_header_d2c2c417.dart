import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../providers/tour_provider.dart';

class StatusHeader extends StatelessWidget implements PreferredSizeWidget {
  final String title;
  final List<Widget>? extraActions;

  const StatusHeader({super.key, required this.title, this.extraActions});

  @override
  Size get preferredSize => const Size.fromHeight(64);

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<TourProvider>();
    final tour = provider.aktuelleTour;
    final compact = MediaQuery.sizeOf(context).width <
        600 * MediaQuery.textScalerOf(context).scale(1);

    return AppBar(
      toolbarHeight: 64,
      title: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(title,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style:
                  const TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
          if (tour != null)
            Text(
              'Fahrer: ${tour.fahrerName} (#${tour.fahrerNummer}) · Tour ${tour.tourId}',
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style:
                  const TextStyle(fontSize: 13, fontWeight: FontWeight.normal),
            ),
        ],
      ),
      actions: [
        // Status-Indikatoren (Netz, GPS, Drucker)
        _buildStatusPill(Icons.wifi, 'Netz', Colors.greenAccent, compact),
        const SizedBox(width: 6),
        _buildStatusPill(Icons.gps_fixed, 'GPS', Colors.greenAccent, compact),
        const SizedBox(width: 6),
        _buildStatusPill(Icons.print, 'Drucker', Colors.orangeAccent, compact),
        const SizedBox(width: 12),
        // High-Contrast Umschalter für direkte Sonneneinstrahlung
        IconButton(
          tooltip: 'Sonnenlicht-Kontrast umschalten',
          icon: Icon(
              provider.highContrast ? Icons.contrast : Icons.brightness_high),
          onPressed: provider.toggleHighContrast,
        ),
        if (extraActions != null) ...extraActions!,
        const SizedBox(width: 8),
      ],
    );
  }

  Widget _buildStatusPill(
      IconData icon, String label, Color color, bool compact) {
    return Tooltip(
      message: label,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
        decoration: BoxDecoration(
          color: Colors.black26,
          borderRadius: BorderRadius.circular(12),
        ),
        child: Row(
          children: [
            Icon(icon, size: 16, color: color),
            if (!compact) ...[
              const SizedBox(width: 4),
              Text(label, style: const TextStyle(fontSize: 12)),
            ],
          ],
        ),
      ),
    );
  }
}
