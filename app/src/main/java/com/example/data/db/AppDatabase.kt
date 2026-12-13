package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.StandardPfandKatalog
import kotlin.math.roundToInt

@Database(
    entities = [
        AktiveTourEntity::class,
        PfandArtikelEntity::class,
        PfandAdminEntity::class,
        FahrerProfilEntity::class,
        AppEinstellungEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tourDao(): TourDao
    abstract fun pfandDao(): PfandDao
    abstract fun fahrerDao(): FahrerDao
    abstract fun einstellungDao(): EinstellungDao

    suspend fun ensureSeeded() {
        val pDao = pfandDao()
        if (pDao.count() == 0) {
            pDao.insertAll(
                StandardPfandKatalog.map {
                    PfandArtikelEntity(
                        nummer = it.nummer,
                        bezeichnung = it.bezeichnung,
                        cent = (it.pfand * 100.0).roundToInt()
                    )
                }
            )
        }
        // Supervisor-Zugang (Nr. 000, PIN: 0000) gehasht anlegen, falls noch kein Admin existiert
        if (pDao.getAdmin() == null) {
            val adminCreds = com.example.domain.PasswordService.hashPassword("0000")
            pDao.saveAdmin(
                PfandAdminEntity(
                    id = 1,
                    salt = adminCreds.salt,
                    hash = adminCreds.hash
                )
            )
        }
        val fDao = fahrerDao()
        // Falls aus Vorversion Demo-Fahrer "000" angelegt wurde, entfernen (000 ist exklusiv Supervisor)
        fDao.getByNummer("000")?.let { existing ->
            if (existing.name == "Demo Admin") {
                fDao.deleteById(existing.id)
            }
        }
        // Demo-Fahrer-Zugang (Nr. 999, PIN: 0000) gehasht anlegen
        if (fDao.getByNummer("999") == null) {
            val driverCreds = com.example.domain.PasswordService.hashPassword("0000")
            val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                .format(java.util.Date())
            fDao.insert(
                FahrerProfilEntity(
                    nummer = "999",
                    name = "Max Mustermann (Demo)",
                    telefon = "+49 89 999000",
                    salt = driverCreds.salt,
                    hash = driverCreds.hash,
                    fehlversuche = 0,
                    gesperrtBis = null,
                    erstelltAm = now,
                    aktualisiertAm = now
                )
            )
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "getraenke_tour.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
