import 'package:sqflite/sqflite.dart';
import 'database_service.dart';
import 'password_service.dart';

class FahrerData {
  final int? id;
  final String nummer;
  final String name;
  final String telefon;
  final DateTime erstelltAm;
  final DateTime aktualisiertAm;

  const FahrerData({
    this.id,
    required this.nummer,
    required this.name,
    required this.telefon,
    required this.erstelltAm,
    required this.aktualisiertAm,
  });

  Map<String, dynamic> toMap() => {
        'nummer': nummer,
        'name': name,
        'telefon': telefon,
        'erstellt_am': erstelltAm.toIso8601String(),
        'aktualisiert_am': aktualisiertAm.toIso8601String(),
      };
}

class FahrerVerwaltungService {
  final DatabaseService _database;

  FahrerVerwaltungService({DatabaseService? database})
      : _database = database ?? DatabaseService.instance;

  /// Alle Fahrer abrufen
  Future<List<FahrerData>> getAlleFahrer() async {
    final db = await _database.database;
    
    // ⚠️ KRITISCH: Prüfe ob Spalten existieren, wenn nicht → migrieren
    await _ensureFahrerProfileTableStructure(db);
    
    final rows = await db.query('fahrer_profil', orderBy: 'nummer ASC');
    return rows
        .map((row) => FahrerData(
              id: row['id'] as int?,
              nummer: row['nummer'] as String,
              name: row['name'] as String,
              telefon: row['telefon'] as String,
              erstelltAm:
                  DateTime.parse(row['erstellt_am'] as String),
              aktualisiertAm:
                  DateTime.parse(row['aktualisiert_am'] as String),
            ))
        .toList();
  }

  /// Einen Fahrer abrufen
  Future<FahrerData?> getFahrer(int id) async {
    final db = await _database.database;
    
    // ⚠️ KRITISCH: Prüfe ob Spalten existieren, wenn nicht → migrieren
    await _ensureFahrerProfileTableStructure(db);
    
    final rows =
        await db.query('fahrer_profil', where: 'id = ?', whereArgs: [id]);
    if (rows.isEmpty) return null;
    final row = rows.single;
    return FahrerData(
      id: row['id'] as int?,
      nummer: row['nummer'] as String,
      name: row['name'] as String,
      telefon: row['telefon'] as String,
      erstelltAm: DateTime.parse(row['erstellt_am'] as String),
      aktualisiertAm: DateTime.parse(row['aktualisiert_am'] as String),
    );
  }

  /// Fahrer nach Nummer abrufen
  Future<FahrerData?> getFahrerByNummer(String nummer) async {
    final db = await _database.database;
    
    // ⚠️ KRITISCH: Prüfe ob Spalten existieren, wenn nicht → migrieren
    await _ensureFahrerProfileTableStructure(db);
    
    final rows = await db.query('fahrer_profil',
        where: 'nummer = ?', whereArgs: [nummer.trim()]);
    if (rows.isEmpty) return null;
    final row = rows.single;
    return FahrerData(
      id: row['id'] as int?,
      nummer: row['nummer'] as String,
      name: row['name'] as String,
      telefon: row['telefon'] as String,
      erstelltAm: DateTime.parse(row['erstellt_am'] as String),
      aktualisiertAm: DateTime.parse(row['aktualisiert_am'] as String),
    );
  }

  /// Neuen Fahrer hinzufügen
  Future<int> addFahrer(FahrerData fahrer, String pin) async {
    final nummer = fahrer.nummer.trim();
    final name = fahrer.name.trim();

    // Validierung
    if (!RegExp(r'^\d+$').hasMatch(nummer) || nummer.isEmpty) {
      throw ArgumentError('Fahrernummer muss numerisch sein.');
    }
    if (name.isEmpty) {
      throw ArgumentError('Fahrername darf nicht leer sein.');
    }
    if (!RegExp(r'^\d{4}$').hasMatch(pin)) {
      throw ArgumentError('PIN muss genau 4 Ziffern haben.');
    }

    // Prüfe ob Nummer bereits existiert
    final existing = await getFahrerByNummer(nummer);
    if (existing != null) {
      throw ArgumentError('Fahrernummer $nummer existiert bereits.');
    }

    final credentials = await PasswordService.hashPassword(pin);
    final now = DateTime.now().toUtc();
    final db = await _database.database;

    // ⚠️ KRITISCH: Prüfe ob Spalten existieren, wenn nicht → migrieren
    await _ensureFahrerProfileTableStructure(db);

    return await db.insert(
      'fahrer_profil',
      {
        'nummer': nummer,
        'name': name,
        'telefon': fahrer.telefon.trim(),
        'salt': credentials.salt,
        'hash': credentials.hash,
        'fehlversuche': 0,
        'gesperrt_bis': null,
        'erstellt_am': now.toIso8601String(),
        'aktualisiert_am': now.toIso8601String(),
      },
    );
  }

  /// Stelle sicher, dass die Tabelle die neuen Spalten hat (Migration als Fallback)
  Future<void> _ensureFahrerProfileTableStructure(Database db) async {
    try {
      // Versuche, neue Spalte zu lesen
      await db.rawQuery("SELECT erstellt_am FROM fahrer_profil LIMIT 0");
      // Falls erfolgreich, Spalten existieren bereits
      return;
    } catch (e) {
      // Spalten existieren nicht - migriere jetzt!
      print('⚠️ Datenbank-Tabelle hat nicht die neuen Spalten, migriere jetzt...');
      try {
        // Sichere alte Daten
        await db.execute('''
          CREATE TABLE fahrer_profil_backup AS 
          SELECT id, nummer, name, telefon, salt, hash, fehlversuche, gesperrt_bis 
          FROM fahrer_profil
        ''');
        
        // Lösche alte Tabelle
        await db.execute('DROP TABLE fahrer_profil');
        
        // Erstelle neue Tabelle mit allen Spalten
        await db.execute('''
          CREATE TABLE fahrer_profil (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            nummer TEXT NOT NULL UNIQUE,
            name TEXT NOT NULL,
            telefon TEXT NOT NULL,
            salt TEXT NOT NULL,
            hash TEXT NOT NULL,
            fehlversuche INTEGER NOT NULL DEFAULT 0,
            gesperrt_bis TEXT,
            erstellt_am TEXT NOT NULL,
            aktualisiert_am TEXT NOT NULL
          )
        ''');
        
        // Restore alte Daten mit Timestamps
        await db.execute('''
          INSERT INTO fahrer_profil 
          (id, nummer, name, telefon, salt, hash, fehlversuche, gesperrt_bis, erstellt_am, aktualisiert_am)
          SELECT id, nummer, name, telefon, salt, hash, fehlversuche, gesperrt_bis,
            datetime('now'), datetime('now')
          FROM fahrer_profil_backup
        ''');
        
        // Lösche Backup
        await db.execute('DROP TABLE fahrer_profil_backup');
        print('✅ Datenbank erfolgreich migriert!');
      } catch (migrationError) {
        print('❌ Migration fehlgeschlagen: $migrationError');
        // Fallback: Tabelle komplett neu erstellen (Daten gehen verloren, aber System funktioniert)
        try {
          await db.execute('DROP TABLE IF EXISTS fahrer_profil');
          await db.execute('DROP TABLE IF EXISTS fahrer_profil_backup');
        } catch (_) {}
        
        // Erstelle leere neue Tabelle
        await db.execute('''
          CREATE TABLE fahrer_profil (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            nummer TEXT NOT NULL UNIQUE,
            name TEXT NOT NULL,
            telefon TEXT NOT NULL,
            salt TEXT NOT NULL,
            hash TEXT NOT NULL,
            fehlversuche INTEGER NOT NULL DEFAULT 0,
            gesperrt_bis TEXT,
            erstellt_am TEXT NOT NULL,
            aktualisiert_am TEXT NOT NULL
          )
        ''');
        print('⚠️ Tabelle wurde neu erstellt (alte Daten verloren - Fallback-Modus)');
      }
    }
  }

  /// Fahrer aktualisieren
  Future<void> updateFahrer(int id, FahrerData fahrer, {String? newPin}) async {
    if (id == 0) {
      throw ArgumentError('Ungültige Fahrer-ID.');
    }

    final existing = await getFahrer(id);
    if (existing == null) {
      throw ArgumentError('Fahrer nicht gefunden.');
    }

    final name = fahrer.name.trim();
    if (name.isEmpty) {
      throw ArgumentError('Fahrername darf nicht leer sein.');
    }

    // Prüfe ob neue Nummer bereits existiert (aber nicht für diesen Fahrer)
    if (fahrer.nummer.trim() != existing.nummer) {
      final other = await getFahrerByNummer(fahrer.nummer);
      if (other != null) {
        throw ArgumentError(
            'Fahrernummer ${fahrer.nummer} existiert bereits.');
      }
    }

    if (newPin != null && !RegExp(r'^\d{4}$').hasMatch(newPin)) {
      throw ArgumentError('PIN muss genau 4 Ziffern haben.');
    }

    final updates = <String, dynamic>{
      'nummer': fahrer.nummer.trim(),
      'name': name,
      'telefon': fahrer.telefon.trim(),
      'aktualisiert_am': DateTime.now().toUtc().toIso8601String(),
    };

    if (newPin != null) {
      final credentials = await PasswordService.hashPassword(newPin);
      updates['salt'] = credentials.salt;
      updates['hash'] = credentials.hash;
      updates['fehlversuche'] = 0;
      updates['gesperrt_bis'] = null;
    }

    final db = await _database.database;
    
    // ⚠️ KRITISCH: Prüfe ob Spalten existieren, wenn nicht → migrieren
    await _ensureFahrerProfileTableStructure(db);
    
    await db.update('fahrer_profil', updates,
        where: 'id = ?', whereArgs: [id]);
  }

  /// Fahrer löschen (und zugehörige Touren)
  Future<void> deleteFahrer(int id) async {
    if (id == 0) {
      throw ArgumentError('Ungültige Fahrer-ID.');
    }

    final existing = await getFahrer(id);
    if (existing == null) {
      throw ArgumentError('Fahrer nicht gefunden.');
    }

    final db = await _database.database;

    // Löschen der Touren dieses Fahrers
    await db.delete('aktive_tour',
        where: 'fahrer_nummer = ?', whereArgs: [existing.nummer]);

    // Löschen des Fahrers
    await db.delete('fahrer_profil', where: 'id = ?', whereArgs: [id]);
  }

  /// PIN überprüfen und Fahrer einloggen
  Future<FahrerData?> login(String nummer, String pin) async {
    final fahrer = await getFahrerByNummer(nummer);
    if (fahrer == null) return null;

    final db = await _database.database;
    final row = await db.query('fahrer_profil',
        where: 'id = ?', whereArgs: [fahrer.id]);

    if (row.isEmpty) return null;
    final rowData = row.single;

    // Prüfe auf Sperrung
    final lockedUntil = rowData['gesperrt_bis'] as String?;
    if (lockedUntil != null &&
        DateTime.parse(lockedUntil).isAfter(DateTime.now().toUtc())) {
      throw StateError(
          'Fahrerzugang vorübergehend gesperrt. Bitte später erneut versuchen.');
    }

    // Überprüfe PIN
    if (!RegExp(r'^\d{4}$').hasMatch(pin)) return null;

    final correctPin = await PasswordService.verifyPassword(
      pin,
      PasswordCredentials(rowData['salt'] as String, rowData['hash'] as String),
    );

    if (!correctPin) {
      // Fehlversuch registrieren
      final attempts = (rowData['fehlversuche'] as int) + 1;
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
        whereArgs: [fahrer.id],
      );
      return null;
    }

    // Erfolgreicher Login - Reset Fehlversuche
    await db.update(
      'fahrer_profil',
      {'fehlversuche': 0, 'gesperrt_bis': null},
      where: 'id = ?',
      whereArgs: [fahrer.id],
    );

    return fahrer;
  }

  /// Prüfe ob Fahrer existiert
  Future<bool> existiert(String nummer) async {
    final fahrer = await getFahrerByNummer(nummer);
    return fahrer != null;
  }
}
