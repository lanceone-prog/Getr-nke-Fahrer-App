package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.model.Auftrag
import com.example.data.model.AuftragsStatus
import com.example.data.model.BruchPosition
import com.example.data.model.CloudConfig
import com.example.data.model.CloudFileItem
import com.example.data.model.CloudFolderType
import com.example.data.model.FahrerData
import com.example.data.model.LeergutPosition
import com.example.data.model.PfandArtikel
import com.example.data.model.Tour
import com.example.data.model.ZahlungsArt
import com.example.data.repository.AppRepository
import com.example.data.service.CloudStorageService
import com.example.data.service.DeviceHardwareStatus
import com.example.data.service.DeviceStatusMonitor
import com.example.data.service.ExportBundle
import com.example.data.service.SecureCredentialStore
import com.example.data.service.TourSyncService
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OtherDriverPrompt(
    val existingDriverNr: String,
    val newDriverNr: String,
    val pin: String,
    val importedJsonContent: String? = null
)

data class AppUiState(
    val isInitializing: Boolean = true,
    val isBusy: Boolean = false,
    val isSupervisorMode: Boolean = false,
    val aktuelleTour: Tour? = null,
    val gespeicherteTourDriver: String? = null,
    val pfandKatalog: List<PfandArtikel> = emptyList(),
    val fahrerListe: List<FahrerData> = emptyList(),
    val serverUrl: String = "",
    val cloudConfig: CloudConfig = CloudConfig(),
    val cloudImportFiles: List<CloudFileItem> = emptyList(),
    val cloudExportFiles: List<CloudFileItem> = emptyList(),
    val cloudStatusMessage: String? = null,
    val cloudFilesError: String? = null,
    val cloudPreviewTitle: String? = null,
    val cloudPreviewContent: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val hardwareStatus: DeviceHardwareStatus = DeviceHardwareStatus(),
    val loginError: String? = null,
    val snackbarMessage: String? = null,
    val otherDriverPrompt: OtherDriverPrompt? = null,
    val pendingExportBundle: ExportBundle? = null,
    val awaitingSoftdrinkCloseConfirm: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val syncService = TourSyncService(application)
    private val credentialStore = SecureCredentialStore(application)
    private val cloudService = CloudStorageService(application, credentialStore)
    private val repository = AppRepository(db, syncService, credentialStore, cloudService)
    private val statusMonitor = DeviceStatusMonitor(application)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var savedTourCache: Tour? = null
    private var storageChecked = false

    init {
        viewModelScope.launch {
            repository.initializeDatabase()
            launch {
                repository.pfandKatalogFlow.collect { katalog ->
                    _uiState.update { it.copy(pfandKatalog = katalog) }
                }
            }
            launch {
                repository.fahrerListeFlow.collect { fahrer ->
                    _uiState.update { it.copy(fahrerListe = fahrer) }
                }
            }
            launch {
                repository.serverUrlFlow.collect { url ->
                    _uiState.update { it.copy(serverUrl = url) }
                }
            }
            launch {
                repository.cloudConfigFlow.collect { cloudCfg ->
                    _uiState.update { it.copy(cloudConfig = cloudCfg) }
                }
            }
            launch {
                statusMonitor.observeStatus().collect { hw ->
                    _uiState.update { it.copy(hardwareStatus = hw) }
                }
            }
            initFromLocalDb()
        }
    }

    private suspend fun initFromLocalDb() {
        try {
            savedTourCache = repository.loadSavedTour()
            storageChecked = true
            _uiState.update {
                it.copy(
                    isInitializing = false,
                    gespeicherteTourDriver = savedTourCache?.fahrerNummer
                )
            }
        } catch (e: Exception) {
            storageChecked = true
            _uiState.update {
                it.copy(
                    isInitializing = false,
                    loginError = "Gespeicherte Tour konnte nicht geladen werden: ${e.message}"
                )
            }
        }
    }

    fun toggleDarkLight() {
        _uiState.update { state ->
            val next = when (state.themeMode) {
                AppThemeMode.DARK -> AppThemeMode.LIGHT
                AppThemeMode.LIGHT -> AppThemeMode.DARK
                AppThemeMode.HIGH_CONTRAST -> AppThemeMode.DARK
            }
            state.copy(themeMode = next)
        }
    }

    fun toggleHighContrast() {
        _uiState.update { state ->
            val next = if (state.themeMode == AppThemeMode.HIGH_CONTRAST) {
                AppThemeMode.LIGHT
            } else {
                AppThemeMode.HIGH_CONTRAST
            }
            state.copy(themeMode = next)
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun dismissOtherDriverPrompt() {
        _uiState.update { it.copy(otherDriverPrompt = null) }
    }

    fun consumePendingExportBundle() {
        _uiState.update { it.copy(pendingExportBundle = null) }
    }

    // --- Login & Tour Loading ---

    fun startDemoTour() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, loginError = null) }
            try {
                val existing = savedTourCache
                val tour = if (existing != null && existing.fahrerNummer == "999") {
                    existing
                } else {
                    repository.createDemoTour("999").also { repository.saveTour(it) }
                }
                savedTourCache = tour
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        aktuelleTour = tour,
                        gespeicherteTourDriver = tour.fahrerNummer,
                        snackbarMessage = "Demo-Tour (Fahrer 999) gestartet"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, loginError = e.message) }
            }
        }
    }

    fun loginAndLoadTour(fahrerNummer: String, pin: String, forceClearOther: Boolean = false) {
        val cleanNr = fahrerNummer.trim()
        if (cleanNr.isEmpty()) {
            _uiState.update { it.copy(loginError = "Bitte Fahrernummer eingeben.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, loginError = null, otherDriverPrompt = null) }
            try {
                // Supervisor-Zugang: Fahrernummer 000 + Supervisor-PIN (Standard Demo: 0000)
                if (cleanNr == "000") {
                    val ok = repository.verifyAdmin(pin)
                    if (!ok) {
                        throw IllegalStateException("Supervisor-PIN ist falsch (Demo: 0000).")
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            isSupervisorMode = true,
                            loginError = null,
                            snackbarMessage = "Supervisor-Bereich geöffnet"
                        )
                    }
                    return@launch
                }

                if (!storageChecked) {
                    throw IllegalStateException("Der lokale Tourenspeicher konnte nicht geprüft werden.")
                }
                val verified = repository.verifyDriverLogin(cleanNr, pin)
                if (verified == null) {
                    throw IllegalStateException(
                        "Mitarbeiternummer oder PIN ist falsch. (Demo-Fahrer: 999 / 0000 · Supervisor: 000 / 0000)"
                    )
                }

                if (forceClearOther) {
                    repository.clearTour()
                    savedTourCache = null
                }

                val existing = savedTourCache
                if (existing != null && existing.fahrerNummer != cleanNr) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            otherDriverPrompt = OtherDriverPrompt(
                                existingDriverNr = existing.fahrerNummer,
                                newDriverNr = cleanNr,
                                pin = pin
                            )
                        )
                    }
                    return@launch
                }

                val tour = existing ?: repository.fetchTourForDriver(cleanNr)
                if (tour.fahrerNummer != cleanNr) {
                    throw IllegalStateException("Die Tour gehört zu einem anderen Fahrer (${tour.fahrerNummer}).")
                }
                repository.saveTour(tour)
                savedTourCache = tour
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        aktuelleTour = tour,
                        gespeicherteTourDriver = tour.fahrerNummer
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, loginError = e.message ?: "Anmeldung fehlgeschlagen.")
                }
            }
        }
    }

    fun importTourFromJsonContent(
        fahrerNummer: String,
        pin: String,
        jsonContent: String,
        forceClearOther: Boolean = false
    ) {
        val cleanNr = fahrerNummer.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, loginError = null, otherDriverPrompt = null) }
            try {
                if (!storageChecked) {
                    throw IllegalStateException("Der lokale Tourenspeicher konnte nicht geprüft werden.")
                }
                val verified = repository.verifyDriverLogin(cleanNr, pin)
                if (verified == null) {
                    throw IllegalStateException("Mitarbeiternummer oder PIN ist falsch.")
                }

                if (forceClearOther) {
                    repository.clearTour()
                    savedTourCache = null
                }

                val existing = savedTourCache
                if (existing != null) {
                    if (existing.fahrerNummer != cleanNr) {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                otherDriverPrompt = OtherDriverPrompt(
                                    existingDriverNr = existing.fahrerNummer,
                                    newDriverNr = cleanNr,
                                    pin = pin,
                                    importedJsonContent = jsonContent
                                )
                            )
                        }
                        return@launch
                    } else {
                        throw IllegalStateException(
                            "Eine Tour ist bereits gespeichert. Bitte diese zuerst abschließen."
                        )
                    }
                }

                val tour = repository.parseTourJson(jsonContent)
                if (tour.fahrerNummer != cleanNr) {
                    throw IllegalStateException("Die Import-Tour gehört zu Fahrer ${tour.fahrerNummer}.")
                }
                repository.saveTour(tour)
                savedTourCache = tour
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        aktuelleTour = tour,
                        gespeicherteTourDriver = tour.fahrerNummer,
                        snackbarMessage = "Tour ${tour.tourId} importiert (${tour.auftraege.size} Aufträge)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, loginError = e.message ?: "Import fehlgeschlagen.")
                }
            }
        }
    }

    fun confirmOtherDriverSwitch() {
        val prompt = _uiState.value.otherDriverPrompt ?: return
        if (prompt.importedJsonContent != null) {
            importTourFromJsonContent(
                fahrerNummer = prompt.newDriverNr,
                pin = prompt.pin,
                jsonContent = prompt.importedJsonContent,
                forceClearOther = true
            )
        } else {
            loginAndLoadTour(
                fahrerNummer = prompt.newDriverNr,
                pin = prompt.pin,
                forceClearOther = true
            )
        }
    }

    fun logoutKeepTour() {
        _uiState.update { it.copy(aktuelleTour = null, isSupervisorMode = false, loginError = null) }
    }

    fun exitSupervisorMode() {
        _uiState.update { it.copy(isSupervisorMode = false, loginError = null) }
    }

    fun updateSupervisorPin(newPinOrPassword: String) {
        viewModelScope.launch {
            runCatching { repository.updateSupervisorPinOrPassword(newPinOrPassword) }
                .onSuccess { showMessage("Supervisor-PIN erfolgreich aktualisiert") }
                .onFailure { showMessage("Fehler: ${it.message}") }
        }
    }

    fun forceClearSavedTour() {
        viewModelScope.launch {
            repository.clearTour()
            savedTourCache = null
            _uiState.update {
                it.copy(
                    aktuelleTour = null,
                    gespeicherteTourDriver = null,
                    snackbarMessage = "Gespeicherte Offline-Tour wurde zurückgesetzt"
                )
            }
        }
    }

    // --- Active Tour Actions ---

    fun saveAbfahrtCheck(kilometer: Int) {
        updateCurrentTour { tour ->
            tour.copy(kilometerStart = kilometer, abfahrtCheckOk = true)
        }
    }

    fun moveAuftrag(fromIndex: Int, toIndex: Int) {
        updateCurrentTour { tour ->
            if (fromIndex !in tour.auftraege.indices || toIndex !in tour.auftraege.indices) return@updateCurrentTour tour
            val mutable = tour.auftraege.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            val reindexed = mutable.mapIndexed { idx, a -> a.copy(sortIndex = idx) }
            tour.copy(auftraege = reindexed)
        }
    }

    fun updatePositionMenge(auftragId: String, posIndex: Int, delta: Int) {
        updateAuftragById(auftragId) { auftrag ->
            val updatedPositions = auftrag.positionen.mapIndexed { idx, pos ->
                if (idx == posIndex) {
                    val next = (pos.mengeIst + delta).coerceIn(0, pos.mengeSoll)
                    pos.copy(mengeIst = next)
                } else {
                    pos
                }
            }
            auftrag.copy(positionen = updatedPositions)
        }
    }

    fun updateFahrerNotiz(auftragId: String, notiz: String, dauerhaft: Boolean) {
        updateAuftragById(auftragId) {
            it.copy(fahrerNotiz = notiz, notizDauerhaftMerken = dauerhaft)
        }
    }

    fun updateLeergutRueckgabe(auftragId: String, leergut: List<LeergutPosition>) {
        updateAuftragById(auftragId) { it.copy(leergutRueckgabe = leergut) }
    }

    fun addBruch(auftragId: String, bruch: BruchPosition) {
        updateAuftragById(auftragId) {
            it.copy(bruchUndZugaben = it.bruchUndZugaben + bruch)
        }
        showMessage("${bruch.menge}x Bruch erfasst")
    }

    fun markAuftragNotAtHome(auftragId: String, fotoPfad: String?) {
        val now = nowIso()
        updateCurrentTour { tour ->
            val target = tour.auftraege.firstOrNull { it.auftragId == auftragId } ?: return@updateCurrentTour tour
            val updated = target.copy(
                status = AuftragsStatus.NICHT_ANGETROFFEN,
                fotoPfad = fotoPfad ?: target.fotoPfad,
                abgeschlossenUm = now
            )
            val remaining = tour.auftraege.filterNot { it.auftragId == auftragId } + updated
            tour.copy(auftraege = remaining.mapIndexed { idx, a -> a.copy(sortIndex = idx) })
        }
        showMessage("Auftrag als „Nicht angetroffen“ ans Ende verschoben")
    }

    fun completeAuftrag(
        auftragId: String,
        zahlungsArtIst: ZahlungsArt,
        unterschriftBase64: String?
    ): Auftrag? {
        val now = nowIso()
        var completed: Auftrag? = null
        updateAuftragById(auftragId, syncToServer = true) { auftrag ->
            auftrag.copy(
                zahlungsArtIst = zahlungsArtIst,
                unterschriftBase64 = unterschriftBase64 ?: auftrag.unterschriftBase64,
                status = AuftragsStatus.ERLEDIGT,
                abgeschlossenUm = now
            ).also { completed = it }
        }
        return completed
    }

    fun adjustLadelisteMenge(artNr: String, delta: Int) {
        updateCurrentTour { tour ->
            val orders = tour.auftraege.toMutableList()
            if (delta < 0) {
                for (i in orders.indices.reversed()) {
                    val order = orders[i]
                    if (order.status == AuftragsStatus.OFFEN) {
                        val posIdx = order.positionen.indexOfFirst { it.artNr == artNr && it.mengeIst > 0 }
                        if (posIdx >= 0) {
                            val newPositions = order.positionen.mapIndexed { idx, p ->
                                if (idx == posIdx) p.copy(mengeIst = p.mengeIst - 1) else p
                            }
                            orders[i] = order.copy(positionen = newPositions)
                            return@updateCurrentTour tour.copy(auftraege = orders)
                        }
                    }
                }
            } else if (delta > 0) {
                for (i in orders.indices) {
                    val order = orders[i]
                    if (order.status == AuftragsStatus.OFFEN) {
                        val posIdx = order.positionen.indexOfFirst {
                            it.artNr == artNr && it.mengeIst < it.mengeSoll
                        }
                        if (posIdx >= 0) {
                            val newPositions = order.positionen.mapIndexed { idx, p ->
                                if (idx == posIdx) p.copy(mengeIst = p.mengeIst + 1) else p
                            }
                            orders[i] = order.copy(positionen = newPositions)
                            return@updateCurrentTour tour.copy(auftraege = orders)
                        }
                    }
                }
            }
            tour
        }
    }

    // --- Day Closing & Export ---

    fun prepareDayClosingExport() {
        val tour = _uiState.value.aktuelleTour ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val bundle = repository.createExportBundle(tour)
                val cloudCfg = _uiState.value.cloudConfig
                var cloudInfo: String? = null
                if (cloudCfg.canExport && cloudCfg.autoUploadExport) {
                    val uploadRes = repository.uploadExportBundleToCloud(bundle, cloudCfg)
                    cloudInfo = if (uploadRes.success) {
                        "Cloud-Export erfolgreich (${uploadRes.transferredCount} Dateien)."
                    } else {
                        "Hinweis Cloud-Export: ${uploadRes.message}"
                    }
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingExportBundle = bundle,
                        awaitingSoftdrinkCloseConfirm = tour.isSoftdrinkTour,
                        snackbarMessage = cloudInfo ?: it.snackbarMessage
                    )
                }
                if (!tour.isSoftdrinkTour) {
                    repository.clearTour()
                    savedTourCache = null
                    _uiState.update {
                        it.copy(
                            aktuelleTour = null,
                            gespeicherteTourDriver = null,
                            snackbarMessage = cloudInfo ?: "Tagesabschluss exportiert & Tour abgeschlossen"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = "Export fehlgeschlagen: ${e.message}")
                }
            }
        }
    }

    fun uploadDayClosingToCloud() {
        val tour = _uiState.value.aktuelleTour ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val bundle = repository.createExportBundle(tour)
                val result = repository.uploadExportBundleToCloud(bundle)
                if (!result.success) {
                    _uiState.update { it.copy(isBusy = false, snackbarMessage = result.message) }
                    return@launch
                }
                if (tour.isSoftdrinkTour) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            awaitingSoftdrinkCloseConfirm = true,
                            snackbarMessage = result.message
                        )
                    }
                } else {
                    repository.clearTour()
                    savedTourCache = null
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            aktuelleTour = null,
                            gespeicherteTourDriver = null,
                            snackbarMessage = "${result.message} Tour abgeschlossen."
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = "Cloud-Export fehlgeschlagen: ${e.message}")
                }
            }
        }
    }

    fun confirmCloseSoftdrinkTour() {
        viewModelScope.launch {
            repository.clearTour()
            savedTourCache = null
            _uiState.update {
                it.copy(
                    aktuelleTour = null,
                    gespeicherteTourDriver = null,
                    awaitingSoftdrinkCloseConfirm = false,
                    snackbarMessage = "Softdrink2000-Tour nach Empfangsprüfung geschlossen"
                )
            }
        }
    }

    fun keepSoftdrinkTourOpen() {
        _uiState.update {
            it.copy(
                awaitingSoftdrinkCloseConfirm = false,
                snackbarMessage = "Tour bleibt lokal auf dem Gerät gespeichert"
            )
        }
    }

    // --- Admin Auth, Pfand & Driver Management ---

    suspend fun hasAdmin(): Boolean = repository.hasAdmin()

    suspend fun createAdmin(password: String) = repository.createAdmin(password)

    suspend fun verifyAdmin(password: String): Boolean = repository.verifyAdmin(password)

    fun savePfandArtikel(artikel: PfandArtikel, isNew: Boolean) {
        viewModelScope.launch {
            runCatching { repository.savePfandArtikel(artikel, isNew) }
                .onSuccess { showMessage(if (isNew) "Pfandartikel angelegt" else "Pfandartikel aktualisiert") }
                .onFailure { showMessage("Fehler: ${it.message}") }
        }
    }

    fun deletePfandArtikel(nummer: String) {
        viewModelScope.launch {
            runCatching { repository.deletePfandArtikel(nummer) }
                .onSuccess { showMessage("Pfandartikel $nummer gelöscht") }
                .onFailure { showMessage("Löschen fehlgeschlagen: ${it.message}") }
        }
    }

    fun importPfandKatalog(jsonContent: String) {
        viewModelScope.launch {
            runCatching { repository.importPfandKatalogJson(jsonContent) }
                .onSuccess { count -> showMessage("$count Pfandartikel aus Softdrink2000 importiert") }
                .onFailure { showMessage("Pfandimport fehlgeschlagen: ${it.message}") }
        }
    }

    fun saveServerUrl(url: String) {
        viewModelScope.launch {
            runCatching { repository.saveServerUrl(url) }
                .onSuccess { showMessage("Server-URL gespeichert") }
                .onFailure { showMessage("Fehler: ${it.message}") }
        }
    }

    // --- Cloud-Dienste (Einstellungen, Dateiliste, Direkt-Import) ---

    fun saveCloudConfig(config: CloudConfig, newSecret: String?, clearSecret: Boolean) {
        viewModelScope.launch {
            runCatching { repository.saveCloudConfig(config, newSecret, clearSecret) }
                .onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            cloudConfig = saved,
                            cloudStatusMessage = "Cloud-Einstellungen gespeichert.",
                            snackbarMessage = "Cloud-Einstellungen gespeichert"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            cloudStatusMessage = "Fehler: ${err.message}",
                            snackbarMessage = "Fehler: ${err.message}"
                        )
                    }
                }
        }
    }

    fun testCloudConnection(config: CloudConfig, overrideSecret: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, cloudStatusMessage = "Prüfe Cloud-Verbindung…") }
            val result = repository.testCloudConnection(config, overrideSecret)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    cloudStatusMessage = result.message,
                    snackbarMessage = result.message
                )
            }
        }
    }

    fun createCloudWebDavFolders(config: CloudConfig, overrideSecret: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, cloudStatusMessage = "Lege Import-/Export-Ordner an…") }
            val result = repository.ensureCloudWebDavFolders(config, overrideSecret)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    cloudStatusMessage = result.message,
                    snackbarMessage = result.message
                )
            }
        }
    }

    fun refreshCloudFiles(
        folderType: CloudFolderType,
        overrideConfig: CloudConfig? = null,
        overrideSecret: String? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, cloudFilesError = null) }
            runCatching {
                repository.listCloudFiles(folderType, overrideConfig, overrideSecret)
            }.onSuccess { files ->
                _uiState.update { state ->
                    when (folderType) {
                        CloudFolderType.IMPORT -> state.copy(
                            isBusy = false,
                            cloudImportFiles = files,
                            cloudFilesError = null,
                            cloudStatusMessage = "${files.size} Datei(en) im Import-Ordner gefunden."
                        )
                        CloudFolderType.EXPORT -> state.copy(
                            isBusy = false,
                            cloudExportFiles = files,
                            cloudFilesError = null,
                            cloudStatusMessage = "${files.size} Datei(en) im Export-Ordner gefunden."
                        )
                    }
                }
            }.onFailure { err ->
                val msg = err.message ?: "Dateiliste konnte nicht geladen werden."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        cloudFilesError = msg,
                        cloudStatusMessage = msg,
                        snackbarMessage = msg
                    )
                }
            }
        }
    }

    fun previewCloudFile(file: CloudFileItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching { repository.downloadCloudFile(file) }
                .onSuccess { text ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            cloudPreviewTitle = file.name,
                            cloudPreviewContent = text
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            snackbarMessage = "Datei konnte nicht geladen werden: ${err.message}"
                        )
                    }
                }
        }
    }

    fun dismissCloudPreview() {
        _uiState.update { it.copy(cloudPreviewTitle = null, cloudPreviewContent = null) }
    }

    fun importPfandFromCloudFile(file: CloudFileItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                val content = repository.downloadCloudFile(file)
                repository.importPfandKatalogJson(content)
            }.onSuccess { count ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        cloudStatusMessage = "$count Pfandartikel aus „${file.name}“ importiert.",
                        snackbarMessage = "$count Pfandartikel aus Cloud importiert"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        cloudStatusMessage = "Pfandimport fehlgeschlagen: ${err.message}",
                        snackbarMessage = "Pfandimport fehlgeschlagen: ${err.message}"
                    )
                }
            }
        }
    }

    fun importTourFromCloudFile(fahrerNummer: String, pin: String, file: CloudFileItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, loginError = null) }
            runCatching { repository.downloadCloudFile(file) }
                .onSuccess { jsonContent ->
                    importTourFromJsonContent(fahrerNummer, pin, jsonContent)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            loginError = "Cloud-Datei konnte nicht geladen werden: ${err.message}"
                        )
                    }
                }
        }
    }

    fun addFahrer(nummer: String, name: String, telefon: String, pin: String) {
        viewModelScope.launch {
            runCatching { repository.addFahrer(nummer, name, telefon, pin) }
                .onSuccess { showMessage("Fahrer $nummer angelegt") }
                .onFailure { showMessage("Fehler: ${it.message}") }
        }
    }

    fun updateFahrer(id: Long, nummer: String, name: String, telefon: String, newPin: String?) {
        viewModelScope.launch {
            runCatching { repository.updateFahrer(id, nummer, name, telefon, newPin) }
                .onSuccess { showMessage("Fahrer aktualisiert") }
                .onFailure { showMessage("Fehler: ${it.message}") }
        }
    }

    fun deleteFahrer(id: Long) {
        viewModelScope.launch {
            runCatching { repository.deleteFahrer(id) }
                .onSuccess {
                    savedTourCache = repository.loadSavedTour()
                    _uiState.update { state ->
                        val activeMatches = state.aktuelleTour != null && savedTourCache == null
                        state.copy(
                            aktuelleTour = if (activeMatches) null else state.aktuelleTour,
                            gespeicherteTourDriver = savedTourCache?.fahrerNummer,
                            snackbarMessage = "Fahrer gelöscht"
                        )
                    }
                }
                .onFailure { showMessage("Fehler: ${it.message}") }
        }
    }

    private fun updateAuftragById(
        auftragId: String,
        syncToServer: Boolean = false,
        transform: (Auftrag) -> Auftrag
    ) {
        var updatedOrder: Auftrag? = null
        val tourId = _uiState.value.aktuelleTour?.tourId
        updateCurrentTour { tour ->
            tour.copy(
                auftraege = tour.auftraege.map { a ->
                    if (a.auftragId == auftragId) transform(a).also { updatedOrder = it } else a
                }
            )
        }
        val order = updatedOrder
        if (syncToServer && tourId != null && order != null && !order.isSoftdrink) {
            viewModelScope.launch {
                repository.syncSingleOrder(tourId, order)
            }
        }
    }

    private fun updateCurrentTour(transform: (Tour) -> Tour) {
        val current = _uiState.value.aktuelleTour ?: return
        val next = transform(current)
        savedTourCache = next
        _uiState.update { it.copy(aktuelleTour = next, gespeicherteTourDriver = next.fahrerNummer) }
        viewModelScope.launch {
            repository.saveTour(next)
        }
    }

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
}
