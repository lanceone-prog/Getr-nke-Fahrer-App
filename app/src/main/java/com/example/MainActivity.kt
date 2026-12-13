package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AuftragsStatus
import com.example.data.model.CloudFolderType
import com.example.data.service.BelegPrintService
import com.example.data.service.ExternalAppsService
import com.example.ui.components.SiphonFloatingBottomBar
import com.example.ui.components.SiphonTabItem
import com.example.ui.components.StatusHeader
import com.example.ui.screens.AbschlussScreen
import com.example.ui.screens.AdminAuthDialog
import com.example.ui.screens.AuftragDetailScreen
import com.example.ui.screens.CloudSettingsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FahrerVerwaltungScreen
import com.example.ui.screens.FertigeAuftraegeScreen
import com.example.ui.screens.LadelisteScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PfandAdminScreen
import com.example.ui.screens.SupervisorHubScreen
import com.example.ui.screens.TagesabschlussScreen
import com.example.ui.screens.TourListeScreen
import com.example.ui.theme.GetraenkeTheme
import com.example.ui.viewmodel.MainViewModel

private sealed interface SubScreen {
    data object None : SubScreen
    data class AuftragDetail(val auftragId: String) : SubScreen
    data class Abschluss(val auftragId: String, val fromArchive: Boolean = false) : SubScreen
    data object Tagesabschluss : SubScreen
    data object PfandAdmin : SubScreen
    data object FahrerAdmin : SubScreen
    data object CloudAdmin : SubScreen
}

private enum class AdminTarget {
    PFAND,
    FAHRER,
    CLOUD
}

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GetraenkeAppRoot(viewModel = viewModel)
        }
    }
}

@Composable
private fun GetraenkeAppRoot(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var subScreen by remember { mutableStateOf<SubScreen>(SubScreen.None) }
    var pendingAdminTarget by remember { mutableStateOf<AdminTarget?>(null) }
    var showLongRouteWarning by remember { mutableStateOf(false) }

    val mainTabs = remember {
        listOf(
            SiphonTabItem("dashboard", "Start", Icons.Rounded.Dashboard),
            SiphonTabItem("tour", "Tour", Icons.Rounded.Route),
            SiphonTabItem("ladung", "Ladung", Icons.Rounded.Inventory2),
            SiphonTabItem("archiv", "Fertig", Icons.Rounded.CheckCircle)
        )
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(uiState.pendingExportBundle) {
        val bundle = uiState.pendingExportBundle
        if (bundle != null) {
            val shared = ExternalAppsService.shareExportBundle(context, bundle)
            if (!shared) {
                viewModel.showMessage("Teilen-Dialog konnte nicht geöffnet werden.")
            }
            viewModel.consumePendingExportBundle()
        }
    }

    // Falls Tour abgeschlossen wurde, Subscreens zurücksetzen (außer Admin-Screens)
    LaunchedEffect(uiState.aktuelleTour == null) {
        if (uiState.aktuelleTour == null &&
            subScreen !is SubScreen.PfandAdmin &&
            subScreen !is SubScreen.FahrerAdmin &&
            subScreen !is SubScreen.CloudAdmin
        ) {
            subScreen = SubScreen.None
            selectedTab = 0
        }
    }

    fun launchMapsRoute() {
        val tour = uiState.aktuelleTour ?: return
        val openCount = tour.auftraege.count { it.status != AuftragsStatus.ERLEDIGT }
        if (openCount > 10) {
            showLongRouteWarning = true
        } else {
            val res = ExternalAppsService.openSortedRoute(context, tour.auftraege)
            res.message?.let { viewModel.showMessage(it) }
        }
    }

    GetraenkeTheme(themeMode = uiState.themeMode) {
        if (showLongRouteWarning) {
            val tour = uiState.aktuelleTour
            val openCount = tour?.auftraege?.count { it.status != AuftragsStatus.ERLEDIGT } ?: 0
            AlertDialog(
                onDismissRequest = { showLongRouteWarning = false },
                title = { Text("Lange Route") },
                text = {
                    Text(
                        "Es werden $openCount Stopps übergeben. Google Maps kann die Anzahl begrenzen " +
                            "oder Ziele auslassen. Bitte die vollständige Route in Google Maps prüfen."
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        showLongRouteWarning = false
                        tour?.let {
                            val res = ExternalAppsService.openSortedRoute(context, it.auftraege)
                            res.message?.let { msg -> viewModel.showMessage(msg) }
                        }
                    }) {
                        Text("Trotzdem öffnen")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLongRouteWarning = false }) { Text("Abbrechen") }
                }
            )
        }

        pendingAdminTarget?.let { target ->
            AdminAuthDialog(
                hasAdminProvider = { viewModel.hasAdmin() },
                onCreateAdmin = { viewModel.createAdmin(it) },
                onVerifyAdmin = { viewModel.verifyAdmin(it) },
                onDismiss = { pendingAdminTarget = null },
                onAuthorized = {
                    pendingAdminTarget = null
                    subScreen = when (target) {
                        AdminTarget.PFAND -> SubScreen.PfandAdmin
                        AdminTarget.FAHRER -> SubScreen.FahrerAdmin
                        AdminTarget.CLOUD -> SubScreen.CloudAdmin
                    }
                }
            )
        }

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    uiState.isInitializing -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    // Admin-Screens sind sowohl vom Login als auch aus der Tour erreichbar
                    subScreen is SubScreen.PfandAdmin -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            StatusHeader(
                                title = "Pfand & Server",
                                tour = uiState.aktuelleTour,
                                hardwareStatus = uiState.hardwareStatus,
                                onToggleHighContrast = viewModel::toggleHighContrast,
                                onNavigateBack = { subScreen = SubScreen.None }
                            )
                            PfandAdminScreen(
                                pfandKatalog = uiState.pfandKatalog,
                                serverUrl = uiState.serverUrl,
                                cloudConfig = uiState.cloudConfig,
                                cloudImportFiles = uiState.cloudImportFiles,
                                isBusy = uiState.isBusy,
                                cloudFilesError = uiState.cloudFilesError,
                                onBack = { subScreen = SubScreen.None },
                                onSavePfand = viewModel::savePfandArtikel,
                                onDeletePfand = viewModel::deletePfandArtikel,
                                onImportPfandJson = viewModel::importPfandKatalog,
                                onRefreshCloudImportFiles = {
                                    viewModel.refreshCloudFiles(CloudFolderType.IMPORT)
                                },
                                onImportPfandFromCloudFile = viewModel::importPfandFromCloudFile,
                                onSaveServerUrl = viewModel::saveServerUrl
                            )
                        }
                    }

                    subScreen is SubScreen.FahrerAdmin -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            StatusHeader(
                                title = "Fahrer-Verwaltung",
                                tour = uiState.aktuelleTour,
                                hardwareStatus = uiState.hardwareStatus,
                                onToggleHighContrast = viewModel::toggleHighContrast,
                                onNavigateBack = { subScreen = SubScreen.None }
                            )
                            FahrerVerwaltungScreen(
                                fahrerListe = uiState.fahrerListe,
                                onBack = { subScreen = SubScreen.None },
                                onAddFahrer = viewModel::addFahrer,
                                onUpdateFahrer = viewModel::updateFahrer,
                                onDeleteFahrer = viewModel::deleteFahrer
                            )
                        }
                    }

                    subScreen is SubScreen.CloudAdmin -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            StatusHeader(
                                title = "Cloud-Dienste",
                                tour = uiState.aktuelleTour,
                                hardwareStatus = uiState.hardwareStatus,
                                onToggleHighContrast = viewModel::toggleHighContrast,
                                onNavigateBack = { subScreen = SubScreen.None }
                            )
                            CloudSettingsScreen(
                                cloudConfig = uiState.cloudConfig,
                                isBusy = uiState.isBusy,
                                cloudImportFiles = uiState.cloudImportFiles,
                                cloudExportFiles = uiState.cloudExportFiles,
                                cloudStatusMessage = uiState.cloudStatusMessage,
                                cloudPreviewTitle = uiState.cloudPreviewTitle,
                                cloudPreviewContent = uiState.cloudPreviewContent,
                                onBack = { subScreen = SubScreen.None },
                                onSaveConfig = viewModel::saveCloudConfig,
                                onTestConnection = viewModel::testCloudConnection,
                                onCreateWebDavFolders = viewModel::createCloudWebDavFolders,
                                onRefreshFiles = viewModel::refreshCloudFiles,
                                onImportPfandFromCloudFile = viewModel::importPfandFromCloudFile,
                                onPreviewCloudFile = viewModel::previewCloudFile,
                                onDismissPreview = viewModel::dismissCloudPreview
                            )
                        }
                    }

                    uiState.isSupervisorMode -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            StatusHeader(
                                title = "Supervisor-Bereich",
                                tour = null,
                                hardwareStatus = uiState.hardwareStatus,
                                onToggleHighContrast = viewModel::toggleHighContrast,
                                onNavigateBack = viewModel::exitSupervisorMode
                            )
                            SupervisorHubScreen(
                                uiState = uiState,
                                onOpenFahrerVerwaltung = { subScreen = SubScreen.FahrerAdmin },
                                onOpenPfandAndServer = { subScreen = SubScreen.PfandAdmin },
                                onOpenCloudSettings = { subScreen = SubScreen.CloudAdmin },
                                onUpdateSupervisorPin = viewModel::updateSupervisorPin,
                                onClearSavedTour = viewModel::forceClearSavedTour,
                                onExitSupervisor = viewModel::exitSupervisorMode
                            )
                        }
                    }

                    uiState.aktuelleTour == null -> {
                        LoginScreen(
                            uiState = uiState,
                            onLogin = { nr, pin -> viewModel.loginAndLoadTour(nr, pin) },
                            onImportJson = { nr, pin, json ->
                                viewModel.importTourFromJsonContent(nr, pin, json)
                            },
                            onRefreshCloudImportFiles = {
                                viewModel.refreshCloudFiles(CloudFolderType.IMPORT)
                            },
                            onImportTourFromCloudFile = { nr, pin, file ->
                                viewModel.importTourFromCloudFile(nr, pin, file)
                            },
                            onStartDemo = viewModel::startDemoTour,
                            onConfirmOtherDriver = viewModel::confirmOtherDriverSwitch,
                            onDismissOtherDriver = viewModel::dismissOtherDriverPrompt,
                            onOpenFahrerVerwaltung = { pendingAdminTarget = AdminTarget.FAHRER },
                            onOpenPfandAdmin = { pendingAdminTarget = AdminTarget.PFAND },
                            onOpenCloudSettings = { pendingAdminTarget = AdminTarget.CLOUD },
                            onToggleTheme = viewModel::toggleDarkLight
                        )
                    }

                    else -> {
                        val tour = uiState.aktuelleTour!!
                        when (val currentSub = subScreen) {
                            is SubScreen.AuftragDetail -> {
                                val auftrag = tour.auftraege.firstOrNull { it.auftragId == currentSub.auftragId }
                                if (auftrag == null) {
                                    subScreen = SubScreen.None
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        StatusHeader(
                                            title = "${auftrag.kunde.name} (${auftrag.belegTyp.label})",
                                            tour = tour,
                                            hardwareStatus = uiState.hardwareStatus,
                                            onToggleHighContrast = viewModel::toggleHighContrast,
                                            onNavigateBack = { subScreen = SubScreen.None }
                                        )
                                        AuftragDetailScreen(
                                            auftrag = auftrag,
                                            pfandKatalog = tour.softdrinkPfandkatalog ?: uiState.pfandKatalog,
                                            onBack = { subScreen = SubScreen.None },
                                            onCallCustomer = { tel ->
                                                if (!ExternalAppsService.dialCustomer(context, tel)) {
                                                    viewModel.showMessage("Telefon-App konnte nicht geöffnet werden.")
                                                }
                                            },
                                            onNavigateCustomer = {
                                                val res = ExternalAppsService.openCustomerNavigation(context, auftrag.kunde)
                                                res.message?.let { viewModel.showMessage(it) }
                                            },
                                            onChangePositionMenge = { posIdx, delta ->
                                                viewModel.updatePositionMenge(auftrag.auftragId, posIdx, delta)
                                            },
                                            onUpdateNotiz = { text, dauerhaft ->
                                                viewModel.updateFahrerNotiz(auftrag.auftragId, text, dauerhaft)
                                            },
                                            onSaveLeergut = { list ->
                                                viewModel.updateLeergutRueckgabe(auftrag.auftragId, list)
                                            },
                                            onAddBruch = { bruch ->
                                                viewModel.addBruch(auftrag.auftragId, bruch)
                                            },
                                            onMarkNotAtHome = { photoPath ->
                                                viewModel.markAuftragNotAtHome(auftrag.auftragId, photoPath)
                                            },
                                            onProceedToAbschluss = {
                                                subScreen = SubScreen.Abschluss(auftrag.auftragId, fromArchive = false)
                                            }
                                        )
                                    }
                                }
                            }

                            is SubScreen.Abschluss -> {
                                val auftrag = tour.auftraege.firstOrNull { it.auftragId == currentSub.auftragId }
                                if (auftrag == null) {
                                    subScreen = SubScreen.None
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        StatusHeader(
                                            title = "Abschluss · ${auftrag.kunde.name}",
                                            tour = tour,
                                            hardwareStatus = uiState.hardwareStatus,
                                            onToggleHighContrast = viewModel::toggleHighContrast,
                                            onNavigateBack = {
                                                subScreen = if (currentSub.fromArchive) {
                                                    SubScreen.None
                                                } else {
                                                    SubScreen.AuftragDetail(auftrag.auftragId)
                                                }
                                            }
                                        )
                                        AbschlussScreen(
                                            auftrag = auftrag,
                                            onBack = {
                                                subScreen = if (currentSub.fromArchive) {
                                                    SubScreen.None
                                                } else {
                                                    SubScreen.AuftragDetail(auftrag.auftragId)
                                                }
                                            },
                                            onComplete = { zahlungsArt, sigB64, shouldPrint ->
                                                val finished = viewModel.completeAuftrag(
                                                    auftragId = auftrag.auftragId,
                                                    zahlungsArtIst = zahlungsArt,
                                                    unterschriftBase64 = sigB64
                                                )
                                                if (shouldPrint && finished != null) {
                                                    if (!BelegPrintService.printAuftrag(context, finished)) {
                                                        viewModel.showMessage("Druckdienst auf diesem Gerät nicht verfügbar.")
                                                    }
                                                }
                                                viewModel.showMessage("Auftrag ${auftrag.auftragId} abgeschlossen")
                                                subScreen = SubScreen.None
                                            }
                                        )
                                    }
                                }
                            }

                            is SubScreen.Tagesabschluss -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    StatusHeader(
                                        title = "Tagesabschluss",
                                        tour = tour,
                                        hardwareStatus = uiState.hardwareStatus,
                                        onToggleHighContrast = viewModel::toggleHighContrast,
                                        onNavigateBack = { subScreen = SubScreen.None }
                                    )
                                    TagesabschlussScreen(
                                        tour = tour,
                                        cloudConfig = uiState.cloudConfig,
                                        isBusy = uiState.isBusy,
                                        awaitingSoftdrinkConfirm = uiState.awaitingSoftdrinkCloseConfirm,
                                        onBack = { subScreen = SubScreen.None },
                                        onExportDayClosing = viewModel::prepareDayClosingExport,
                                        onUploadDayClosingToCloud = viewModel::uploadDayClosingToCloud,
                                        onConfirmCloseSoftdrinkTour = {
                                            viewModel.confirmCloseSoftdrinkTour()
                                            subScreen = SubScreen.None
                                        },
                                        onKeepSoftdrinkTourOpen = {
                                            viewModel.keepSoftdrinkTourOpen()
                                            subScreen = SubScreen.None
                                        }
                                    )
                                }
                            }

                            else -> {
                                // Haupt-Workspace mit schwebender Siphon-Navigationsleiste
                                val headerTitle = when (selectedTab) {
                                    0 -> "Übersicht"
                                    1 -> "Tour Liste"
                                    2 -> "Ladeliste & Bestand"
                                    else -> "Fertige Aufträge"
                                }
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        StatusHeader(
                                            title = headerTitle,
                                            tour = tour,
                                            hardwareStatus = uiState.hardwareStatus,
                                            onToggleHighContrast = viewModel::toggleHighContrast
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                        ) {
                                            when (selectedTab) {
                                                0 -> DashboardScreen(
                                                    tour = tour,
                                                    cloudStatusLabel = uiState.cloudConfig.shortStatusLabel,
                                                    onSaveAbfahrtCheck = viewModel::saveAbfahrtCheck,
                                                    onOpenTourListe = { selectedTab = 1 },
                                                    onOpenLadeliste = { selectedTab = 2 },
                                                    onStartMapsRoute = { launchMapsRoute() },
                                                    onOpenFertigeAuftraege = { selectedTab = 3 },
                                                    onOpenWhatsApp = {
                                                        if (!ExternalAppsService.openWhatsApp(context)) {
                                                            viewModel.showMessage(
                                                                "WhatsApp konnte nicht geöffnet werden. Bitte prüfen, ob WhatsApp installiert ist."
                                                            )
                                                        }
                                                    },
                                                    onOpenTagesabschluss = { subScreen = SubScreen.Tagesabschluss },
                                                    onOpenPfandAdmin = { pendingAdminTarget = AdminTarget.PFAND },
                                                    onOpenFahrerVerwaltung = { pendingAdminTarget = AdminTarget.FAHRER },
                                                    onOpenCloudSettings = { pendingAdminTarget = AdminTarget.CLOUD },
                                                    onLogout = viewModel::logoutKeepTour
                                                )

                                                1 -> TourListeScreen(
                                                    tour = tour,
                                                    onMoveAuftrag = viewModel::moveAuftrag,
                                                    onOpenAuftrag = { id -> subScreen = SubScreen.AuftragDetail(id) },
                                                    onStartMapsRoute = { launchMapsRoute() }
                                                )

                                                2 -> LadelisteScreen(
                                                    tour = tour,
                                                    onAdjustMenge = viewModel::adjustLadelisteMenge
                                                )

                                                else -> FertigeAuftraegeScreen(
                                                    tour = tour,
                                                    onOpenReprint = { id ->
                                                        subScreen = SubScreen.Abschluss(id, fromArchive = true)
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    SiphonFloatingBottomBar(
                                        items = mainTabs,
                                        selectedIndex = selectedTab,
                                        onSelect = { selectedTab = it },
                                        onToggleTheme = viewModel::toggleDarkLight,
                                        modifier = Modifier.align(Alignment.BottomCenter)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
