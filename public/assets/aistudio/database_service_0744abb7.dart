import 'dart:convert';
import 'package:path/path.dart';
import 'package:sqflite/sqflite.dart';
import '../models/pfand_katalog.dart';
import '../models/tour_models.dart';

class DatabaseService {
  static final DatabaseService instance = DatabaseService._init();
  static Database? _database;
  static Future<Database>? _opening;

  DatabaseService._init();

  Future<Database> get database async {
    if (_database != null) return _database!;
    final opening = _opening ??= _initDB('getraenke_tour.db');
    try {
      return _database = await opening;
    } finally {
      if (identical(_opening, opening)) _opening = null;
    }
  }

  Future<Database> _initDB(String filePath) async {
    final dbPath = await getDatabasesPath();
    final path = join(dbPath, filePath);

    return await openDatabase(
      path,
      version: 3,
      onCreate: (db, version) async {
        await db.execute('''
          CREATE TABLE aktive_tour (
            id INTEGER PRIMARY KEY,
            tour_id TEXT,
            fahrer_nummer TEXT,
            json_daten TEXT,
            aktualisiert_am TEXT
          )
        ''');
        await _createPfandTables(db);
        await _createFahrerTable(db);
      },
      onUpgrade: (db, oldVersion, newVersion) async {
        if (oldVersion < 2) await _createPfandTables(db);
        if (oldVersion < 3) {
          // Migration von v2 zu v3: Tabelle migrieren oder neu erstellen
          try {
            // Prüfe ob alte Tabelle existiert
            final tables = await db.rawQuery(
              "SELECT name FROM sqlite_master WHERE type='table' AND name='fahrer_profil'"
            );
            
            if (tables.isNotEmpty) {
              // Alte Tabelle existiert - migrieren
              try {
                // Versuche, die Spalten zu prüfen
                await db.rawQuery("SELECT erstellt_am FROM fahrer_profil LIMIT 0");
                // Falls erfolgreich, Spalten existieren bereits - nichts zu tun
              } catch (e) {
                // Spalten existieren nicht - migrieren
                // Sichere alte Daten
                await db.execute('''
                  CREATE TABLE fahrer_profil_backup AS 
                  SELECT id, nummer, name, telefon, salt, hash, fehlversuche, gesperrt_bis 
                  FROM fahrer_profil
                ''');
                
                // Lösche alte Tabelle
                await db.execute('DROP TABLE fahrer_profil');
                
                // Erstelle neue Tabelle
                await _createFahrerTable(db);
                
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
              }
            } else {
              // Tabelle existiert nicht - erstelle sie neu
              await _createFahrerTable(db);
            }
          } catch (e) {
            // Falls Fehler, versuche Tabelle einfach neu zu erstellen
            try {
              await db.execute('DROP TABLE IF EXISTS fahrer_profil');
              await db.execute('DROP TABLE IF EXISTS fahrer_profil_backup');
            } catch (_) {}
            await _createFahrerTable(db);
          }
        }
      },
    );
  }

  Future<void> _createFahrerTable(Database db) async {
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
  }

  Future<void> _createPfandTables(Database db) async {
    await db.execute('''
      CREATE TABLE pfand_artikel (
        nummer TEXT PRIMARY KEY COLLATE NOCASE,
        bezeichnung TEXT NOT NULL,
        cent INTEGER NOT NULL CHECK (cent >= 0)
      )
    ''');
    await db.execute('''
      CREATE TABLE pfand_admin (
        id INTEGER PRIMARY KEY CHECK (id = 1),
        salt TEXT NOT NULL,
        hash TEXT NOT NULL
      )
    ''');
    final batch = db.batch();
    for (final artikel in pfandKatalog) {
      batch.insert('pfand_artikel', {
        'nummer': artikel.nummer,
        'bezeichnung': artikel.bezeichnung,
        'cent': (artikel.pfand * 100).round(),
      });
    }
    await batch.commit(noResult: true);
  }

  /// Speichert den kompletten aktuellen Stand der Tour sofort lokal (Auto-Save)
  Future<void> saveTour(Tour tour) async {
    final db = await instance.database;
    await db.insert(
      'aktive_tour',
      {
        'id': 1, // Wir halten immer die aktuell aktive Tagestour unter ID 1
        'tour_id': tour.tourId,
        'fahrer_nummer': tour.fahrerNummer,
        'json_daten': jsonEncode(tour.toJson()),
        'aktualisiert_am': DateTime.now().toIso8601String(),
      },
      conflictAlgorithm: ConflictAlgorithm.replace,
    );
  }

  /// Lädt die gespeicherte Tour beim App-Start wiederherstellbar aus SQLite
  Future<Tour?> loadActiveTour() async {
    final db = await instance.database;
    final maps = await db.query('aktive_tour', where: 'id = ?', whereArgs: [1]);

    if (maps.isNotEmpty) {
      final jsonStr = maps.first['json_daten'] as String;
      return Tour.fromJson(jsonDecode(jsonStr));
    }
    return null;
  }

  /// Löscht die lokale Tour nach erfolgreichem Tagesabschluss
  Future<void> clearTour() async {
    final db = await instance.database;
    await db.delete('aktive_tour');
  }
}
