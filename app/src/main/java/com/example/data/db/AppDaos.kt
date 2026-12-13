package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TourDao {
    @Query("SELECT * FROM aktive_tour WHERE id = 1 LIMIT 1")
    fun observeActiveTour(): Flow<AktiveTourEntity?>

    @Query("SELECT * FROM aktive_tour WHERE id = 1 LIMIT 1")
    suspend fun getActiveTour(): AktiveTourEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTour(entity: AktiveTourEntity)

    @Query("DELETE FROM aktive_tour")
    suspend fun clearTour()

    @Query("DELETE FROM aktive_tour WHERE fahrer_nummer = :fahrerNummer")
    suspend fun clearTourForDriver(fahrerNummer: String)
}

@Dao
interface PfandDao {
    @Query("SELECT * FROM pfand_artikel ORDER BY nummer COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<PfandArtikelEntity>>

    @Query("SELECT COUNT(*) FROM pfand_artikel")
    suspend fun count(): Int

    @Query("SELECT * FROM pfand_artikel WHERE LOWER(nummer) = LOWER(:nummer) LIMIT 1")
    suspend fun findByNummer(nummer: String): PfandArtikelEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: PfandArtikelEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<PfandArtikelEntity>)

    @Update
    suspend fun update(entity: PfandArtikelEntity): Int

    @Query("DELETE FROM pfand_artikel WHERE nummer = :nummer")
    suspend fun deleteByNummer(nummer: String): Int

    @Query("DELETE FROM pfand_artikel")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceCatalog(entities: List<PfandArtikelEntity>) {
        deleteAll()
        insertAll(entities)
    }

    @Query("SELECT * FROM pfand_admin WHERE id = 1 LIMIT 1")
    suspend fun getAdmin(): PfandAdminEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAdmin(admin: PfandAdminEntity)
}

@Dao
interface FahrerDao {
    @Query("SELECT * FROM fahrer_profil ORDER BY nummer ASC")
    fun observeAll(): Flow<List<FahrerProfilEntity>>

    @Query("SELECT * FROM fahrer_profil ORDER BY nummer ASC")
    suspend fun getAll(): List<FahrerProfilEntity>

    @Query("SELECT * FROM fahrer_profil WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FahrerProfilEntity?

    @Query("SELECT * FROM fahrer_profil WHERE nummer = :nummer LIMIT 1")
    suspend fun getByNummer(nummer: String): FahrerProfilEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: FahrerProfilEntity): Long

    @Update
    suspend fun update(entity: FahrerProfilEntity)

    @Query("DELETE FROM fahrer_profil WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE fahrer_profil SET fehlversuche = :attempts, gesperrt_bis = :lockedUntil WHERE id = :id")
    suspend fun updateLockState(id: Long, attempts: Int, lockedUntil: Long?)
}

@Dao
interface EinstellungDao {
    @Query("SELECT value FROM app_einstellung WHERE `key` = :key LIMIT 1")
    suspend fun getValue(key: String): String?

    @Query("SELECT value FROM app_einstellung WHERE `key` = :key LIMIT 1")
    fun observeValue(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: AppEinstellungEntity)
}
