package com.example.data.repository

import com.example.data.db.AktiveTourEntity
import com.example.data.db.AppDatabase
import com.example.data.db.AppEinstellungEntity
import com.example.data.db.FahrerProfilEntity
import com.example.data.db.PfandAdminEntity
import com.example.data.db.PfandArtikelEntity
import com.example.data.model.Auftrag
import com.example.data.model.CloudConfig
import com.example.data.model.CloudFileItem
import com.example.data.model.CloudFolderType
import com.example.data.model.CloudMode
import com.example.data.model.CloudOperationResult
import com.example.data.model.CloudPreset
import com.example.data.model.FahrerData
import com.example.data.model.PfandArtikel
import com.example.data.model.Tour
import com.example.data.service.CloudStorageService
import com.example.data.service.ExportBundle
import com.example.data.service.PfandImportService
import com.example.data.service.SecureCredentialStore
import com.example.data.service.TourSyncService
import com.example.domain.PasswordCredentials
import com.example.domain.PasswordService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

class AppRepository(
    private val db: AppDatabase,
    private val syncService: TourSyncService,
    private val credentialStore: SecureCredentialStore,
    private val cloudService: CloudStorageService
) {
    companion object {
        private const val KEY_SERVER_URL = "erp_server_url"
        private const val KEY_CLOUD_CONFIG = "cloud_config_v1"
        private const val LOCK_DURATION_MS = 5 * 60 * 1000L
        private const val MAX_ATTEMPTS = 5
    }

    val pfandKatalogFlow: Flow<List<PfandArtikel>> =
        db.pfandDao().observeAll().map { list ->
            list.map { PfandArtikel(it.nummer, it.bezeichnung, it.cent / 100.0) }
        }

    val fahrerListeFlow: Flow<List<FahrerData>> =
        db.fahrerDao().observeAll().map { list ->
            list.map { it.toDomain() }
        }

    val serverUrlFlow: Flow<String> =
        db.einstellungDao().observeValue(KEY_SERVER_URL).map { it ?: "" }

    val cloudConfigFlow: Flow<CloudConfig> =
        db.einstellungDao().observeValue(KEY_CLOUD_CONFIG).map { raw ->
            parseCloudConfig(raw)
        }

    suspend fun initializeDatabase() {
        db.ensureSeeded()
    }

    suspend fun getServerUrl(): String =
        db.einstellungDao().getValue(KEY_SERVER_URL) ?: ""

    suspend fun saveServerUrl(url: String) {
        val clean = url.trim()
        if (clean.isNotEmpty() && !clean.startsWith("https://") && !clean.startsWith("http://")) {
            throw IllegalArgumentException("Die Server-URL muss mit https:// oder http:// beginnen.")
        }
        db.einstellungDao().put(AppEinstellungEntity(KEY_SERVER_URL, clean))
    }

    // --- Cloud-Dienste (WebDAV & Cloud-Ordner) ---

    suspend fun getCloudConfig(): CloudConfig =
        parseCloudConfig(db.einstellungDao().getValue(KEY_CLOUD_CONFIG))

    suspend fun saveCloudConfig(
        config: CloudConfig,
        newSecret: String?,
        clearSecret: Boolean = false
    ): CloudConfig {
        val cleanUrl = config.webDavBaseUrl.trim()
        if (config.mode == CloudMode.WEBDAV && cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
            throw IllegalArgumentException("Die Cloud-URL muss aus Sicherheitsgründen mit https:// beginnen.")
        }
        when {
            clearSecret -> credentialStore.clearCloudSecret()
            !newSecret.isNullOrEmpty() -> credentialStore.saveCloudSecret(newSecret)
        }
        val cleanConfig = config.copy(
            webDavBaseUrl = cleanUrl,
            username = config.username.trim(),
            importFolder = config.importFolder.trim().trim('/'),
            exportFolder = config.exportFolder.trim().trim('/'),
            hasStoredSecret = credentialStore.hasCloudSecret()
        )
        val json = JSONObject().apply {
            put("mode", cleanConfig.mode.name)
            put("preset", cleanConfig.preset.name)
            put("webdav_url", cleanConfig.webDavBaseUrl)
            put("username", cleanConfig.username)
            put("import_folder", cleanConfig.importFolder)
            put("export_folder", cleanConfig.exportFolder)
            put("saf_import_uri", cleanConfig.safImportTreeUri)
            put("saf_import_label", cleanConfig.safImportLabel)
            put("saf_export_uri", cleanConfig.safExportTreeUri)
            put("saf_export_label", cleanConfig.safExportLabel)
            put("auto_upload_export", cleanConfig.autoUploadExport)
        }
        db.einstellungDao().put(AppEinstellungEntity(KEY_CLOUD_CONFIG, json.toString()))
        return cleanConfig
    }

    suspend fun testCloudConnection(
        config: CloudConfig,
        overrideSecret: String? = null
    ): CloudOperationResult = cloudService.testConnection(config, overrideSecret)

    suspend fun ensureCloudWebDavFolders(
        config: CloudConfig,
        overrideSecret: String? = null
    ): CloudOperationResult = cloudService.ensureWebDavFolders(config, overrideSecret)

    suspend fun listCloudFiles(
        folderType: CloudFolderType,
        overrideConfig: CloudConfig? = null,
        overrideSecret: String? = null
    ): List<CloudFileItem> {
        val cfg = overrideConfig ?: getCloudConfig()
        return cloudService.listFiles(cfg, folderType, overrideSecret)
    }

    suspend fun downloadCloudFile(
        file: CloudFileItem,
        overrideConfig: CloudConfig? = null,
        overrideSecret: String? = null
    ): String {
        val cfg = overrideConfig ?: getCloudConfig()
        return cloudService.downloadFileContent(cfg, file, overrideSecret)
    }

    suspend fun uploadExportBundleToCloud(
        bundle: ExportBundle,
        overrideConfig: CloudConfig? = null
    ): CloudOperationResult {
        val cfg = overrideConfig ?: getCloudConfig()
        return cloudService.uploadExportBundle(cfg, bundle)
    }

    private fun parseCloudConfig(raw: String?): CloudConfig {
        val hasSecret = credentialStore.hasCloudSecret()
        if (raw.isNullOrBlank()) {
            return CloudConfig(hasStoredSecret = hasSecret)
        }
        return runCatching {
            val obj = JSONObject(raw)
            val mode = runCatching { CloudMode.valueOf(obj.optString("mode", CloudMode.OFF.name)) }
                .getOrDefault(CloudMode.OFF)
            val preset = runCatching { CloudPreset.valueOf(obj.optString("preset", CloudPreset.NEXTCLOUD.name)) }
                .getOrDefault(CloudPreset.NEXTCLOUD)
            CloudConfig(
                mode = mode,
                preset = preset,
                webDavBaseUrl = obj.optString("webdav_url", ""),
                username = obj.optString("username", ""),
                hasStoredSecret = hasSecret,
                importFolder = obj.optString("import_folder", "softdrink/import"),
                exportFolder = obj.optString("export_folder", "softdrink/export"),
                safImportTreeUri = obj.optString("saf_import_uri", ""),
                safImportLabel = obj.optString("saf_import_label", ""),
                safExportTreeUri = obj.optString("saf_export_uri", ""),
                safExportLabel = obj.optString("saf_export_label", ""),
                autoUploadExport = obj.optBoolean("auto_upload_export", true)
            )
        }.getOrDefault(CloudConfig(hasStoredSecret = hasSecret))
    }

    // --- Tour Persistence & Sync ---

    suspend fun loadSavedTour(): Tour? {
        val entity = db.tourDao().getActiveTour() ?: return null
        return Tour.fromJson(JSONObject(entity.jsonDaten))
    }

    suspend fun saveTour(tour: Tour) {
        db.tourDao().upsertTour(
            AktiveTourEntity(
                id = 1,
                tourId = tour.tourId,
                fahrerNummer = tour.fahrerNummer,
                jsonDaten = tour.toJson().toString(),
                aktualisiertAm = nowIso()
            )
        )
    }

    suspend fun clearTour() {
        db.tourDao().clearTour()
    }

    suspend fun fetchTourForDriver(fahrerNummer: String): Tour {
        val url = getServerUrl()
        return syncService.fetchTourForDriver(fahrerNummer, url)
    }

    fun createDemoTour(fahrerNummer: String = "999"): Tour =
        syncService.createDemoTour(fahrerNummer)

    fun parseTourJson(content: String): Tour =
        syncService.parseTourForImport(content)

    suspend fun syncSingleOrder(tourId: String, auftrag: Auftrag): Boolean {
        val url = getServerUrl()
        if (url.isBlank()) return false
        return syncService.syncSingleOrder(tourId, auftrag, url)
    }

    suspend fun createExportBundle(tour: Tour): ExportBundle =
        syncService.createDayClosingExport(tour)

    // --- Admin Auth ---

    suspend fun hasAdmin(): Boolean = db.pfandDao().getAdmin() != null

    suspend fun createAdmin(password: String) {
        if (password.length < PasswordService.MINIMUM_ADMIN_LENGTH) {
            throw IllegalArgumentException("Das Passwort muss mindestens 8 Zeichen haben.")
        }
        val creds = PasswordService.hashPassword(password)
        db.pfandDao().saveAdmin(PfandAdminEntity(id = 1, salt = creds.salt, hash = creds.hash))
    }

    suspend fun updateSupervisorPinOrPassword(newSecret: String) {
        val clean = newSecret.trim()
        if (clean.length < 4) {
            throw IllegalArgumentException("Supervisor-PIN/Passwort muss mindestens 4 Zeichen haben.")
        }
        val creds = PasswordService.hashPassword(clean)
        db.pfandDao().saveAdmin(PfandAdminEntity(id = 1, salt = creds.salt, hash = creds.hash))
    }

    suspend fun verifyAdmin(password: String): Boolean {
        val admin = db.pfandDao().getAdmin()
            ?: throw IllegalStateException("Administrator-Zugang nicht eingerichtet.")
        return PasswordService.verifyPassword(password, PasswordCredentials(admin.salt, admin.hash))
    }

    // --- Pfandverwaltung ---

    suspend fun savePfandArtikel(artikel: PfandArtikel, isNew: Boolean) {
        val nummer = artikel.nummer.trim()
        val bez = artikel.bezeichnung.trim()
        val pfand = artikel.pfand
        if (nummer.isEmpty() ||
            bez.isEmpty() ||
            !pfand.isFinite() ||
            pfand < 0.0 ||
            pfand > 9_999_999.99 ||
            abs(pfand * 100.0 - round(pfand * 100.0)) > 0.000001
        ) {
            throw IllegalArgumentException("Ungültiger Pfandartikel.")
        }
        val entity = PfandArtikelEntity(
            nummer = nummer,
            bezeichnung = bez,
            cent = (pfand * 100.0).roundToInt()
        )
        if (isNew) {
            if (db.pfandDao().findByNummer(nummer) != null) {
                throw IllegalArgumentException("Pfandnummer \"$nummer\" existiert bereits.")
            }
            db.pfandDao().insert(entity)
        } else {
            val updated = db.pfandDao().update(entity)
            if (updated != 1) throw IllegalStateException("Pfandartikel nicht gefunden.")
        }
    }

    suspend fun deletePfandArtikel(nummer: String) {
        val deleted = db.pfandDao().deleteByNummer(nummer)
        if (deleted != 1) throw IllegalStateException("Pfandartikel nicht gefunden.")
    }

    suspend fun importPfandKatalogJson(content: String): Int {
        val artikel = PfandImportService.parse(content)
        db.pfandDao().replaceCatalog(
            artikel.map {
                PfandArtikelEntity(
                    nummer = it.nummer.trim(),
                    bezeichnung = it.bezeichnung.trim(),
                    cent = (it.pfand * 100.0).roundToInt()
                )
            }
        )
        return artikel.size
    }

    // --- Fahrerverwaltung (Unified!) ---

    suspend fun addFahrer(nummer: String, name: String, telefon: String, pin: String): Long {
        val cleanNr = nummer.trim()
        val cleanName = name.trim()
        if (!Regex("""^\d+$""").matches(cleanNr)) {
            throw IllegalArgumentException("Fahrernummer muss numerisch sein.")
        }
        if (cleanName.isEmpty()) {
            throw IllegalArgumentException("Fahrername darf nicht leer sein.")
        }
        if (!Regex("""^\d{4}$""").matches(pin)) {
            throw IllegalArgumentException("PIN muss genau 4 Ziffern haben.")
        }
        if (db.fahrerDao().getByNummer(cleanNr) != null) {
            throw IllegalArgumentException("Fahrernummer $cleanNr existiert bereits.")
        }
        val creds = PasswordService.hashPassword(pin)
        val now = nowIso()
        return db.fahrerDao().insert(
            FahrerProfilEntity(
                nummer = cleanNr,
                name = cleanName,
                telefon = telefon.trim(),
                salt = creds.salt,
                hash = creds.hash,
                fehlversuche = 0,
                gesperrtBis = null,
                erstelltAm = now,
                aktualisiertAm = now
            )
        )
    }

    suspend fun updateFahrer(
        id: Long,
        nummer: String,
        name: String,
        telefon: String,
        newPin: String?
    ) {
        val existing = db.fahrerDao().getById(id)
            ?: throw IllegalArgumentException("Fahrer nicht gefunden.")
        val cleanNr = nummer.trim()
        val cleanName = name.trim()
        if (!Regex("""^\d+$""").matches(cleanNr)) {
            throw IllegalArgumentException("Fahrernummer muss numerisch sein.")
        }
        if (cleanName.isEmpty()) {
            throw IllegalArgumentException("Fahrername darf nicht leer sein.")
        }
        if (cleanNr != existing.nummer && db.fahrerDao().getByNummer(cleanNr) != null) {
            throw IllegalArgumentException("Fahrernummer $cleanNr existiert bereits.")
        }
        if (!newPin.isNullOrEmpty() && !Regex("""^\d{4}$""").matches(newPin)) {
            throw IllegalArgumentException("PIN muss genau 4 Ziffern haben.")
        }
        val creds = if (!newPin.isNullOrEmpty()) PasswordService.hashPassword(newPin) else null
        db.fahrerDao().update(
            existing.copy(
                nummer = cleanNr,
                name = cleanName,
                telefon = telefon.trim(),
                salt = creds?.salt ?: existing.salt,
                hash = creds?.hash ?: existing.hash,
                fehlversuche = if (creds != null) 0 else existing.fehlversuche,
                gesperrtBis = if (creds != null) null else existing.gesperrtBis,
                aktualisiertAm = nowIso()
            )
        )
    }

    suspend fun deleteFahrer(id: Long) {
        val existing = db.fahrerDao().getById(id)
            ?: throw IllegalArgumentException("Fahrer nicht gefunden.")
        db.tourDao().clearTourForDriver(existing.nummer)
        db.fahrerDao().deleteById(id)
    }

    suspend fun verifyDriverLogin(nummer: String, pin: String): FahrerData? {
        val cleanNr = nummer.trim()
        val entity = db.fahrerDao().getByNummer(cleanNr) ?: return null
        val nowMs = System.currentTimeMillis()
        val lockedUntil = entity.gesperrtBis
        if (lockedUntil != null && lockedUntil > nowMs) {
            throw IllegalStateException(
                "Fahrerzugang vorübergehend gesperrt. Bitte später erneut versuchen."
            )
        }
        if (!Regex("""^\d{4}$""").matches(pin)) return null
        val ok = PasswordService.verifyPassword(pin, PasswordCredentials(entity.salt, entity.hash))
        if (!ok) {
            val attempts = entity.fehlversuche + 1
            val locked = attempts >= MAX_ATTEMPTS
            db.fahrerDao().updateLockState(
                id = entity.id,
                attempts = if (locked) 0 else attempts,
                lockedUntil = if (locked) nowMs + LOCK_DURATION_MS else null
            )
            return null
        }
        db.fahrerDao().updateLockState(id = entity.id, attempts = 0, lockedUntil = null)
        return entity.toDomain()
    }

    private fun FahrerProfilEntity.toDomain() = FahrerData(
        id = id,
        nummer = nummer,
        name = name,
        telefon = telefon,
        erstelltAm = erstelltAm,
        aktualisiertAm = aktualisiertAm
    )

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
}
