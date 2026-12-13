import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'providers/tour_provider.dart';
import 'providers/pfand_provider.dart';
import 'screens/dashboard_screen.dart';
import 'screens/fertige_auftraege_screen.dart';
import 'screens/ladeliste_screen.dart';
import 'screens/login_screen.dart';
import 'screens/tagesabschluss_screen.dart';
import 'screens/tour_liste_screen.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(
    MultiProvider(
      providers: [
        ChangeNotifierProvider(create: (_) => TourProvider()..initFromLocalDb()),
        ChangeNotifierProvider(create: (_) => PfandProvider()..load()),
      ],
      child: const GetraenkeZustellungApp(),
    ),
  );
}

class GetraenkeZustellungApp extends StatelessWidget {
  const GetraenkeZustellungApp({super.key});

  @override
  Widget build(BuildContext context) {
    final provider = context.watch<TourProvider>();

    return MaterialApp(
      title: 'Getränke-Zustellung',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        useMaterial3: true,
        colorSchemeSeed: Colors.blue,
        brightness: Brightness.light,
        scaffoldBackgroundColor: provider.highContrast ? Colors.white : Colors.grey.shade100,
      ),
      routes: {
        '/tour_liste': (_) => const TourListeScreen(),
        '/ladeliste': (_) => const LadelisteScreen(),
        '/fertige_auftraege': (_) => const FertigeAuftraegeScreen(),
        '/tagesabschluss': (_) => const TagesabschlussScreen(),
      },
      home: provider.isLoading
          ? const Scaffold(body: Center(child: CircularProgressIndicator()))
          : (provider.aktuelleTour == null ? const LoginScreen() : const DashboardScreen()),
    );
  }
}

