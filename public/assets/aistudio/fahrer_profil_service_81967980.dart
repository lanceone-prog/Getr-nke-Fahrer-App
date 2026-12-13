import 'package:sqflite/sqflite.dart';

import 'database_service.dart';
import 'password_service.dart';

class FahrerProfil {
  final String nummer;
  final String name;
  final String telefon;

  const FahrerProfil(
      {required this.nummer, required this.name, required this.telefon});
}

class FahrerProfilService {
  final DatabaseService _database;

  FahrerProfilService({DatabaseService? database})
      : _database = database ?? DatabaseService.instance;

  Future<FahrerProfil?> laden() async {
    final db = await _database.database;
    final rows =
        await db.query('fahrer_profil', where: 'id = ?', whereArgs: [1]);
    if (rows.isEmpty) return null;
    final row = rows.single;
    return FahrerProfil(
      nummer: row['nummer'] as String,
      name: row['name'] as String,
      telefon: row['telefon'] as String,
    );
  }

  Future<void> speichern(FahrerProfil profil, String pin) async {
    final nummer = profil.nummer.trim();
    final name = profil.name.trim();
    if (!RegExp(r'^\d+$').hasMatch(nummer) || name.isEmpty) {
      throw StateError(
          'Bitte eine gültige Mitarbeiternummer und einen Namen eingeben.');
    }
    if (!RegExp(r'^\d{4}$').hasMatch(pin)) {
      throw StateError('Die Fahrer-PIN muss genau vier Ziffern haben.');
    }
    final aktiveTour = await _database.loadActiveTour();
    if (aktiveTour != null && aktiveTour.fahrerNummer != nummer) {
      throw StateError(
          'Eine gespeicherte Tour gehört zu einer anderen Mitarbeiternummer.');
    }
    final credentials = await PasswordService.hashPassword(pin);
    final db = await _database.database;
    await db.insert(
      'fahrer_profil',
      {
        'id': 1,
        'nummer': nummer,
        'name': name,
        'telefon': profil.telefon.trim(),
        'salt': credentials.salt,
        'hash': credentials.hash,
        'fehlversuche': 0,
        'gesperrt_bis': null,
        'erstellt_am': DateTime.now().toIso8601String(),
        'aktualisiert_am': DateTime.now().toIso8601String(),
      },
      conflictAlgorithm: ConflictAlgorithm.replace,
    );
  }

  Future<bool> pruefen(String nummer, String pin) async {
    final db = await _database.database;
    final rows =
        await db.query('fahrer_profil', where: 'id = ?', whereArgs: [1]);
    if (rows.isEmpty) {
      throw StateError(
          'Bitte zuerst ein Fahrerprofil durch den Administrator einrichten.');
    }
    final row = rows.single;
    final lockedUntil = row['gesperrt_bis'] as String?;
    if (lockedUntil != null &&
        DateTime.parse(lockedUntil).isAfter(DateTime.now().toUtc())) {
      throw StateError(
          'Fahrerzugang vorübergehend gesperrt. Bitte später erneut versuchen.');
    }
    final correctPin = await PasswordService.verifyPassword(
      pin,
      PasswordCredentials(row['salt'] as String, row['hash'] as String),
    );
    if (nummer.trim() == row['nummer'] &&
        correctPin &&
        RegExp(r'^\d{4}$').hasMatch(pin)) {
      await db.update(
          'fahrer_profil', {'fehlversuche': 0, 'gesperrt_bis': null},
          where: 'id = ?', whereArgs: [1]);
      return true;
    }
    final attempts = (row['fehlversuche'] as int) + 1;
    final locked = attempts >= 5;
    await db.update(
      'fahrer_profil',
      {
        'fehlversuche': locked ? 0 : attempts,
        'gesperrt_bis': locked
            ? DateTime.now()
                .toUtc()
                .add(const Duration(minutes: 5))
                .toIso8601String()
            : null,
      },
      where: 'id = ?',
      whereArgs: [1],
    );
    return false;
  }
}
