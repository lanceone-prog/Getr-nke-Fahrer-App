import 'package:flutter/material.dart';
import '../models/tour_models.dart';
import '../services/database_service.dart';
import '../services/fahrer_verwaltung_service.dart';
import '../services/sync_service.dart';

class TourProvider extends ChangeNotifier {
  final SyncService _syncService;
  final DatabaseService _db = DatabaseService.instance;
  final FahrerVerwaltungService _fahrerVerwaltung = FahrerVerwaltungService();

  TourProvider({SyncService? syncService})
      : _syncService = syncService ?? SyncService();

  Tour? _aktuelleTour;
  Tour? _gespeicherteTour;
  bool _speicherGeprueft = false;
  bool _isLoading = false;
  bool _highContrast = false;
  String? _errorMessage;

  Tour? get aktuelleTour => _aktuelleTour;
  bool get isLoading => _isLoading;
  bool get highContrast => _highContrast;
  String? get errorMessage => _errorMessage;

  void toggleHighContrast() {
    _highContrast = !_highContrast;
    notifyListeners();
  }

  /// Prüft beim App-Start, ob noch eine aktive Tour offline gespeichert ist
  Future<void> initFromLocalDb() async {
    _isLoading = true;
    notifyListeners();
    try {
      _gespeicherteTour = await _db.loadActiveTour();
      _speicherGeprueft = true;
    } on Exception catch (error) {
      _errorMessage = 'Gespeicherte Tour konnte nicht geladen werden: $error';
    } on TypeError catch (error) {
      _errorMessage = 'Gespeicherte Tour enthält ungültige Daten: $error';
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  /// Login & Abruf der Tour per Fahrernummer
  Future<bool> loginAndLoadTour(String fahrerNummer, String pin) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();

    try {
      if (!_speicherGeprueft) {
        throw StateError(
            'Der lokale Tourenspeicher konnte nicht geprüft werden.');
      }
      if (await _fahrerVerwaltung.login(fahrerNummer, pin) == null) {
        throw StateError('Mitarbeiternummer oder PIN ist falsch.');
      }
      
      // Falls Tour von anderem Fahrer existiert: Nachfragen ob löschen
      if (_gespeicherteTour != null &&
          _gespeicherteTour!.fahrerNummer != fahrerNummer.trim()) {
        throw StateError(
            'other_driver:${_gespeicherteTour!.fahrerNummer}');
      }
      
      final tour = _gespeicherteTour ??
          await _syncService.fetchTourForDriver(fahrerNummer.trim());
      if (tour.fahrerNummer != fahrerNummer.trim()) {
        throw StateError('Die Tour gehört zu einem anderen Fahrer.');
      }
      await _db.saveTour(tour);
      _gespeicherteTour = tour;
      _aktuelleTour = tour;
      _isLoading = false;
      notifyListeners();
      return true;
    } on StateError catch (error) {
      _errorMessage = error.message.toString();
    } on Exception catch (error) {
      _errorMessage = 'Tour konnte nicht geladen werden: $error';
    }
    _isLoading = false;
    notifyListeners();
    return false;
  }

  /// Alte Tour löschen und dann neu anmelden
  Future<bool> loginWithClearOldTour(String fahrerNummer, String pin) async {
    await _clearTour();
    return loginAndLoadTour(fahrerNummer, pin);
  }

  /// Alternativer Datei-Import (JSON)
  Future<bool> importFromFile(String fahrerNummer, String pin) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      if (!_speicherGeprueft) {
        throw StateError(
            'Der lokale Tourenspeicher konnte nicht geprüft werden.');
      }
      if (await _fahrerVerwaltung.login(fahrerNummer, pin) == null) {
        throw StateError('Mitarbeiternummer oder PIN ist falsch.');
      }
      if (_gespeicherteTour != null) {
        throw StateError(
            'Eine Tour ist bereits gespeichert. Bitte diese zuerst abschließen.');
      }
      final tour = await _syncService.importTourFromFile();
      if (tour != null) {
        if (tour.fahrerNummer != fahrerNummer.trim()) {
          throw StateError('Die Tour gehört zu einem anderen Fahrer.');
        }
        await _db.saveTour(tour);
        _gespeicherteTour = tour;
        _aktuelleTour = tour;
        return true;
      }
    } on StateError catch (error) {
      _errorMessage = error.message.toString();
    } on FormatException catch (error) {
      _errorMessage = error.message;
    } on TypeError catch (error) {
      _errorMessage = 'Die Importdatei enthält ungültige Daten: $error';
    } on Exception catch (error) {
      _errorMessage = 'Fehler beim Lesen der Import-Datei: $error';
    } finally {
      _isLoading = false;
      notifyListeners();
    }
    return false;
  }

  /// Abfahrtscheck speichern
  Future<void> saveAbfahrtCheck(int kilometer) async {
    if (_aktuelleTour == null) return;
    _aktuelleTour!.kilometerStart = kilometer;
    _aktuelleTour!.abfahrtCheckOk = true;
    await _db.saveTour(_aktuelleTour!);
    notifyListeners();
  }

  /// Drag & Drop Sortierung der Tour-Liste speichern
  Future<void> reorderAuftraege(int oldIndex, int newIndex) async {
    if (_aktuelleTour == null) return;
    if (newIndex > oldIndex) newIndex -= 1;

    final item = _aktuelleTour!.auftraege.removeAt(oldIndex);
    _aktuelleTour!.auftraege.insert(newIndex, item);

    for (int i = 0; i < _aktuelleTour!.auftraege.length; i++) {
      _aktuelleTour!.auftraege[i].sortIndex = i;
    }

    await _db.saveTour(_aktuelleTour!);
    notifyListeners();
  }

  /// Speichert Änderungen an einem Auftrag (Mengen, Leergut, Abschluss, Zahlungsart)
  Future<void> updateAuftrag(Auftrag auftrag,
      {bool syncToServer = false}) async {
    if (_aktuelleTour == null) return;
    await _db.saveTour(_aktuelleTour!);
    notifyListeners();

    if (syncToServer && auftrag.softdrinkOriginal == null) {
      await _syncService.syncSingleOrder(_aktuelleTour!.tourId, auftrag);
    }
  }

  /// Kunde nicht angetroffen -> Status setzen & ans Ende der Liste schieben
  Future<void> markAsNotAtHome(Auftrag auftrag, String? fotoPfad) async {
    if (_aktuelleTour == null) return;
    auftrag.status = AuftragsStatus.nichtAngetroffen;
    auftrag.fotoPfad = fotoPfad;
    auftrag.abgeschlossenUm = DateTime.now();

    _aktuelleTour!.auftraege.remove(auftrag);
    _aktuelleTour!.auftraege.add(auftrag);

    await _db.saveTour(_aktuelleTour!);
    notifyListeners();
  }

  /// Tagesabschluss exportieren & lokale Tour beenden
  Future<void> finishDayAndExport() async {
    if (_aktuelleTour == null) return;
    await _syncService.exportDayClosing(_aktuelleTour!);
    if (_aktuelleTour!.softdrinkPfandkatalog != null) return;
    await _clearTour();
  }

  Future<void> closeExportedSoftdrinkTour() async {
    if (_aktuelleTour?.softdrinkPfandkatalog == null) {
      throw StateError('Keine aktive Softdrink-Tour vorhanden.');
    }
    await _clearTour();
  }

  Future<void> _clearTour() async {
    await _db.clearTour();
    _aktuelleTour = null;
    _gespeicherteTour = null;
    notifyListeners();
  }
}
