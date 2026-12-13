package com.example.data.model

enum class CloudMode(val label: String) {
    OFF("Aus (nur lokal)"),
    WEBDAV("WebDAV-Cloud"),
    SAF_FOLDER("Cloud-Ordner (Gerät / Drive / OneDrive)")
}

enum class CloudPreset(
    val displayName: String,
    val urlHint: String,
    val description: String
) {
    NEXTCLOUD(
        displayName = "Nextcloud / OwnCloud",
        urlHint = "https://cloud.firma.de/remote.php/dav/files/BENUTZER/",
        description = "Ideal für eigene Firmen-Cloud (App-Passwort empfohlen)"
    ),
    HIDRIVE(
        displayName = "STRATO HiDrive",
        urlHint = "https://webdav.hidrive.strato.com/users/BENUTZER/",
        description = "Deutscher Cloud-Speicher mit WebDAV-Freigabe"
    ),
    MAGENTACLOUD(
        displayName = "MagentaCLOUD",
        urlHint = "https://magentacloud.de/remote.php/dav/files/BENUTZER/",
        description = "Telekom Cloud über WebDAV-App-Passwort"
    ),
    CUSTOM(
        displayName = "Synology / Eigener WebDAV",
        urlHint = "https://nas.firma.de:5006/",
        description = "NAS oder beliebiger HTTPS-WebDAV-Server"
    )
}

data class CloudConfig(
    val mode: CloudMode = CloudMode.OFF,
    val preset: CloudPreset = CloudPreset.NEXTCLOUD,
    val webDavBaseUrl: String = "",
    val username: String = "",
    val hasStoredSecret: Boolean = false,
    val importFolder: String = "softdrink/import",
    val exportFolder: String = "softdrink/export",
    val safImportTreeUri: String = "",
    val safImportLabel: String = "",
    val safExportTreeUri: String = "",
    val safExportLabel: String = "",
    val autoUploadExport: Boolean = true
) {
    val isConfigured: Boolean
        get() = when (mode) {
            CloudMode.OFF -> false
            CloudMode.WEBDAV -> webDavBaseUrl.isNotBlank()
            CloudMode.SAF_FOLDER -> safImportTreeUri.isNotBlank() || safExportTreeUri.isNotBlank()
        }

    val canImport: Boolean
        get() = when (mode) {
            CloudMode.OFF -> false
            CloudMode.WEBDAV -> webDavBaseUrl.isNotBlank()
            CloudMode.SAF_FOLDER -> safImportTreeUri.isNotBlank()
        }

    val canExport: Boolean
        get() = when (mode) {
            CloudMode.OFF -> false
            CloudMode.WEBDAV -> webDavBaseUrl.isNotBlank()
            CloudMode.SAF_FOLDER -> safExportTreeUri.isNotBlank()
        }

    val shortStatusLabel: String
        get() = when (mode) {
            CloudMode.OFF -> "Aus"
            CloudMode.WEBDAV -> if (webDavBaseUrl.isNotBlank()) "WebDAV" else "Offen"
            CloudMode.SAF_FOLDER -> if (isConfigured) "Ordner" else "Offen"
        }
}

enum class CloudFolderType(val label: String) {
    IMPORT("Import-Ordner"),
    EXPORT("Export-Ordner")
}

data class CloudFileItem(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val lastModified: String,
    val folderType: CloudFolderType,
    val isJson: Boolean = name.endsWith(".json", ignoreCase = true)
)

data class CloudOperationResult(
    val success: Boolean,
    val message: String,
    val transferredCount: Int = 0
)
