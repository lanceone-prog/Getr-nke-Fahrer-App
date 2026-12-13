import 'package:flutter/foundation.dart';
import '../models/pfand_katalog.dart';
import '../services/database_service.dart';
import '../services/password_service.dart';

class PfandProvider extends ChangeNotifier {
  List<PfandArtikel> _artikel = [];
  bool _isLoading = true;
  String? _error;

  List<PfandArtikel> get artikel => List.unmodifiable(_artikel);
  bool get isLoading => _isLoading;
  String? get error => _error;

  Future<void> load() async {
    _isLoading = true;
    _error = null;
    notifyListeners();
    try {
      final db = await DatabaseService.instance.database;
      final rows = await db.query('pfand_artikel', orderBy: 'nummer');
      _artikel = [
        for (final row in rows)
          PfandArtikel(row['nummer'] as String, row['bezeichnung'] as String,
              (row['cent'] as int) / 100),
      ];
    } catch (error) {
      _error = 'Pfandartikel konnten nicht geladen werden: $error';
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<bool> hasAdmin() async {
    final db = await DatabaseService.instance.database;
    return (await db.query('pfand_admin', columns: ['id'], limit: 1))
        .isNotEmpty;
  }

  Future<void> createAdmin(String password) async {
    if (password.length < PasswordService.minimumLength) {
      throw StateError('Das Passwort muss mindestens 8 Zeichen haben.');
    }
    final credentials = await PasswordService.hashPassword(password);
    final db = await DatabaseService.instance.database;
    await db.insert('pfand_admin',
        {'id': 1, 'salt': credentials.salt, 'hash': credentials.hash});
  }

  Future<bool> verifyAdmin(String password) async {
    final db = await DatabaseService.instance.database;
    final rows = await db.query('pfand_admin', where: 'id = ?', whereArgs: [1]);
    if (rows.length != 1) {
      throw StateError('Administrator-Zugang nicht eingerichtet.');
    }
    return PasswordService.verifyPassword(
        password,
        PasswordCredentials(
            rows.single['salt'] as String, rows.single['hash'] as String));
  }

  Future<void> save(PfandArtikel artikel, {bool neu = false}) async {
    if (artikel.nummer.trim().isEmpty ||
        artikel.bezeichnung.trim().isEmpty ||
        !artikel.pfand.isFinite ||
        artikel.pfand < 0 ||
        artikel.pfand > 9999999.99 ||
        ((artikel.pfand * 100) - (artikel.pfand * 100).round()).abs() >
            0.000001) {
      throw StateError('Ungültiger Pfandartikel.');
    }
    final db = await DatabaseService.instance.database;
    final values = {
      'nummer': artikel.nummer,
      'bezeichnung': artikel.bezeichnung,
      'cent': (artikel.pfand * 100).round(),
    };
    if (neu) {
      await db.insert('pfand_artikel', values);
    } else {
      final updated = await db.update('pfand_artikel', values,
          where: 'nummer = ?', whereArgs: [artikel.nummer]);
      if (updated != 1) throw StateError('Pfandartikel nicht gefunden.');
    }
    await load();
    if (_error != null) throw StateError(_error!);
  }

  Future<void> delete(String nummer) async {
    final db = await DatabaseService.instance.database;
    final deleted = await db
        .delete('pfand_artikel', where: 'nummer = ?', whereArgs: [nummer]);
    if (deleted != 1) throw StateError('Pfandartikel nicht gefunden.');
    await load();
    if (_error != null) throw StateError(_error!);
  }

  Future<void> ersetzeKatalog(List<PfandArtikel> artikel) async {
    if (artikel.isEmpty) throw StateError('Der Pfandkatalog ist leer.');
    final nummern = <String>{};
    for (final item in artikel) {
      if (item.nummer.trim().isEmpty ||
          item.bezeichnung.trim().isEmpty ||
          !item.pfand.isFinite ||
          item.pfand < 0 ||
          item.pfand > 9999999.99 ||
          (item.pfand * 100 - (item.pfand * 100).round()).abs() > 0.000001 ||
          !nummern.add(item.nummer.trim().toLowerCase())) {
        throw StateError('Der Pfandkatalog enthält ungültige Artikel.');
      }
    }
    final db = await DatabaseService.instance.database;
    await db.transaction((txn) async {
      await txn.delete('pfand_artikel');
      final batch = txn.batch();
      for (final item in artikel) {
        batch.insert('pfand_artikel', {
          'nummer': item.nummer.trim(),
          'bezeichnung': item.bezeichnung.trim(),
          'cent': (item.pfand * 100).round(),
        });
      }
      await batch.commit(noResult: true);
    });
    await load();
    if (_error != null) throw StateError(_error!);
  }
}
