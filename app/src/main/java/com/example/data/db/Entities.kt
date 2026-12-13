package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "aktive_tour")
data class AktiveTourEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "tour_id") val tourId: String,
    @ColumnInfo(name = "fahrer_nummer") val fahrerNummer: String,
    @ColumnInfo(name = "json_daten") val jsonDaten: String,
    @ColumnInfo(name = "aktualisiert_am") val aktualisiertAm: String
)

@Entity(tableName = "pfand_artikel")
data class PfandArtikelEntity(
    @PrimaryKey val nummer: String,
    val bezeichnung: String,
    val cent: Int
)

@Entity(tableName = "pfand_admin")
data class PfandAdminEntity(
    @PrimaryKey val id: Int = 1,
    val salt: String,
    val hash: String
)

@Entity(
    tableName = "fahrer_profil",
    indices = [Index(value = ["nummer"], unique = true)]
)
data class FahrerProfilEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nummer: String,
    val name: String,
    val telefon: String,
    val salt: String,
    val hash: String,
    val fehlversuche: Int = 0,
    @ColumnInfo(name = "gesperrt_bis") val gesperrtBis: Long? = null,
    @ColumnInfo(name = "erstellt_am") val erstelltAm: String,
    @ColumnInfo(name = "aktualisiert_am") val aktualisiertAm: String
)

@Entity(tableName = "app_einstellung")
data class AppEinstellungEntity(
    @PrimaryKey val key: String,
    val value: String
)
