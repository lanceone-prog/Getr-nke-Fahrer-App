package com.example.data.service

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Xml
import com.example.data.model.CloudConfig
import com.example.data.model.CloudFileItem
import com.example.data.model.CloudFolderType
import com.example.data.model.CloudMode
import com.example.data.model.CloudOperationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Echter Cloud-Dateizugriff für Softdrink2000 Import- und Export-Dateien.
 * Unterstützt zwei Wege ohne breite Speicher-Berechtigungen:
 * 1. WebDAV (Nextcloud, OwnCloud, STRATO HiDrive, MagentaCLOUD, Synology NAS) über HTTPS + OkHttp.
 * 2. Cloud- & Geräte-Ordner über Android Storage Access Framework (Google Drive, OneDrive, Dropbox, Nextcloud-App).
 */
class CloudStorageService(
    private val context: Context,
    private val credentialStore: SecureCredentialStore
) {
    companion object {
        private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:">
  <d:prop>
    <d:displayname/>
    <d:getcontentlength/>
    <d:getlastmodified/>
    <d:resourcetype/>
  </d:prop>
</d:propfind>"""
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val textMediaType = "text/plain; charset=utf-8".toMediaType()
    private val csvMediaType = "text/csv; charset=utf-8".toMediaType()

    suspend fun testConnection(
        config: CloudConfig,
        overrideSecret: String? = null
    ): CloudOperationResult = withContext(Dispatchers.IO) {
        when (config.mode) {
            CloudMode.OFF -> CloudOperationResult(
                success = false,
                message = "Cloud-Synchronisation ist deaktiviert."
            )

            CloudMode.WEBDAV -> testWebDavConnection(config, overrideSecret)
            CloudMode.SAF_FOLDER -> testSafFolders(config)
        }
    }

    suspend fun ensureWebDavFolders(
        config: CloudConfig,
        overrideSecret: String? = null
    ): CloudOperationResult = withContext(Dispatchers.IO) {
        if (config.mode != CloudMode.WEBDAV) {
            return@withContext CloudOperationResult(false, "Nur im WebDAV-Modus verfügbar.")
        }
        runCatching {
            val baseUrl = validateWebDavBaseUrl(config.webDavBaseUrl)
            val secret = resolveSecret(overrideSecret)
            val importSegments = sanitizeRelativeSegments(config.importFolder)
            val exportSegments = sanitizeRelativeSegments(config.exportFolder)
            createDirectoryHierarchy(baseUrl, importSegments, config.username, secret)
            createDirectoryHierarchy(baseUrl, exportSegments, config.username, secret)
            CloudOperationResult(
                success = true,
                message = "Import- und Export-Ordner wurden in der Cloud geprüft/angelegt."
            )
        }.getOrElse { err ->
            CloudOperationResult(false, "Ordner konnten nicht angelegt werden: ${err.message}")
        }
    }

    suspend fun listFiles(
        config: CloudConfig,
        folderType: CloudFolderType,
        overrideSecret: String? = null
    ): List<CloudFileItem> = withContext(Dispatchers.IO) {
        when (config.mode) {
            CloudMode.OFF -> emptyList()
            CloudMode.WEBDAV -> listWebDavFiles(config, folderType, overrideSecret)
            CloudMode.SAF_FOLDER -> listSafFiles(config, folderType)
        }
    }

    suspend fun downloadFileContent(
        config: CloudConfig,
        file: CloudFileItem,
        overrideSecret: String? = null
    ): String = withContext(Dispatchers.IO) {
        when (config.mode) {
            CloudMode.OFF -> throw IllegalStateException("Cloud-Dienst ist deaktiviert.")
            CloudMode.WEBDAV -> downloadWebDavFile(config, file, overrideSecret)
            CloudMode.SAF_FOLDER -> downloadSafFile(file)
        }
    }

    suspend fun uploadExportBundle(
        config: CloudConfig,
        bundle: ExportBundle,
        overrideSecret: String? = null
    ): CloudOperationResult = withContext(Dispatchers.IO) {
        if (!config.canExport) {
            return@withContext CloudOperationResult(
                success = false,
                message = "Kein Cloud-Export-Ziel konfiguriert."
            )
        }
        when (config.mode) {
            CloudMode.OFF -> CloudOperationResult(false, "Cloud-Dienst ist deaktiviert.")
            CloudMode.WEBDAV -> uploadBundleToWebDav(config, bundle, overrideSecret)
            CloudMode.SAF_FOLDER -> uploadBundleToSaf(config, bundle)
        }
    }

    // --- WebDAV Implementation ---

    private fun testWebDavConnection(
        config: CloudConfig,
        overrideSecret: String?
    ): CloudOperationResult {
        return runCatching {
            val baseUrl = validateWebDavBaseUrl(config.webDavBaseUrl)
            val secret = resolveSecret(overrideSecret)
            val importSegments = sanitizeRelativeSegments(config.importFolder)
            val targetUrl = appendSegments(baseUrl, importSegments, trailingSlash = true)

            val request = buildWebDavRequest(
                url = targetUrl,
                method = "PROPFIND",
                username = config.username,
                secret = secret,
                body = PROPFIND_BODY.toRequestBody(xmlMediaType)
            )
                .header("Depth", "0")
                .build()

            client.newCall(request).execute().use { response ->
                when (response.code) {
                    200, 207 -> CloudOperationResult(
                        success = true,
                        message = "Verbindung erfolgreich! Import-Ordner erreichbar (HTTP ${response.code})."
                    )
                    401, 403 -> CloudOperationResult(
                        success = false,
                        message = "Zugriff verweigert (HTTP ${response.code}). Bitte Benutzername & App-Passwort prüfen."
                    )
                    404 -> {
                        // Prüfe Basis-URL, ob nur der Unterordner fehlt
                        val rootReq = buildWebDavRequest(
                            url = baseUrl,
                            method = "PROPFIND",
                            username = config.username,
                            secret = secret,
                            body = PROPFIND_BODY.toRequestBody(xmlMediaType)
                        ).header("Depth", "0").build()
                        client.newCall(rootReq).execute().use { rootResp ->
                            if (rootResp.code == 200 || rootResp.code == 207) {
                                CloudOperationResult(
                                    success = true,
                                    message = "Server erreichbar, aber Ordner '${config.importFolder}' fehlt noch. Tippe auf „Ordner anlegen“."
                                )
                            } else {
                                CloudOperationResult(
                                    success = false,
                                    message = "WebDAV-Pfad nicht gefunden (HTTP 404). Bitte URL prüfen."
                                )
                            }
                        }
                    }
                    else -> CloudOperationResult(
                        success = false,
                        message = "Server antwortete mit HTTP ${response.code}."
                    )
                }
            }
        }.getOrElse { err ->
            CloudOperationResult(
                success = false,
                message = "Verbindungsfehler: ${err.message ?: "Server nicht erreichbar"}"
            )
        }
    }

    private fun createDirectoryHierarchy(
        baseUrl: HttpUrl,
        segments: List<String>,
        username: String,
        secret: String
    ) {
        val current = mutableListOf<String>()
        for (segment in segments) {
            current.add(segment)
            val dirUrl = appendSegments(baseUrl, current, trailingSlash = true)
            val req = buildWebDavRequest(
                url = dirUrl,
                method = "MKCOL",
                username = username,
                secret = secret,
                body = ByteArray(0).toRequestBody(null)
            ).build()
            client.newCall(req).execute().use { resp ->
                // 201 Created, 405 Method Not Allowed (bereits vorhanden), 301/200 ok
                if (resp.code !in setOf(200, 201, 204, 301, 405)) {
                    throw IllegalStateException("Ordner '$segment' (HTTP ${resp.code})")
                }
            }
        }
    }

    private fun listWebDavFiles(
        config: CloudConfig,
        folderType: CloudFolderType,
        overrideSecret: String?
    ): List<CloudFileItem> {
        val baseUrl = validateWebDavBaseUrl(config.webDavBaseUrl)
        val secret = resolveSecret(overrideSecret)
        val folderPath = when (folderType) {
            CloudFolderType.IMPORT -> config.importFolder
            CloudFolderType.EXPORT -> config.exportFolder
        }
        val segments = sanitizeRelativeSegments(folderPath)
        val folderUrl = appendSegments(baseUrl, segments, trailingSlash = true)

        val request = buildWebDavRequest(
            url = folderUrl,
            method = "PROPFIND",
            username = config.username,
            secret = secret,
            body = PROPFIND_BODY.toRequestBody(xmlMediaType)
        )
            .header("Depth", "1")
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code != 200 && response.code != 207) {
                throw IllegalStateException("Cloud-Ordner konnte nicht gelesen werden (HTTP ${response.code}).")
            }
            val xmlBody = response.body?.string().orEmpty()
            return parseWebDavPropfind(xmlBody, folderUrl, folderType)
        }
    }

    private fun parseWebDavPropfind(
        xmlBody: String,
        folderUrl: HttpUrl,
        folderType: CloudFolderType
    ): List<CloudFileItem> {
        val results = mutableListOf<CloudFileItem>()
        val normalizedFolderPath = folderUrl.encodedPath.trimEnd('/')

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        parser.setInput(StringReader(xmlBody))

        var inResponse = false
        var href = ""
        var displayName = ""
        var contentLength = 0L
        var lastModified = ""
        var isCollection = false
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val localName = parser.name.orEmpty().lowercase(Locale.US)
                    currentTag = localName
                    if (localName == "response") {
                        inResponse = true
                        href = ""
                        displayName = ""
                        contentLength = 0L
                        lastModified = ""
                        isCollection = false
                    } else if (inResponse && localName == "collection") {
                        isCollection = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val text = parser.text.orEmpty().trim()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "href" -> href += text
                                "displayname" -> displayName = text
                                "getcontentlength" -> contentLength = text.toLongOrNull() ?: 0L
                                "getlastmodified" -> lastModified = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val localName = parser.name.orEmpty().lowercase(Locale.US)
                    if (localName == "response" && inResponse) {
                        inResponse = false
                        val cleanHrefPath = runCatching {
                            if (href.startsWith("http://") || href.startsWith("https://")) {
                                Uri.parse(href).encodedPath.orEmpty()
                            } else {
                                href
                            }
                        }.getOrDefault(href).trimEnd('/')

                        val isSelfFolder = cleanHrefPath.equals(normalizedFolderPath, ignoreCase = true)
                        if (!isCollection && !isSelfFolder && cleanHrefPath.isNotBlank()) {
                            val rawFileName = displayName.ifBlank {
                                cleanHrefPath.substringAfterLast('/')
                            }
                            val decodedName = runCatching {
                                URLDecoder.decode(rawFileName, "UTF-8")
                            }.getOrDefault(rawFileName)

                            val safeName = sanitizeFilename(decodedName)
                            if (safeName.isNotBlank() && !safeName.startsWith(".")) {
                                results.add(
                                    CloudFileItem(
                                        id = safeName,
                                        name = safeName,
                                        sizeBytes = contentLength,
                                        lastModified = lastModified.ifBlank { "—" },
                                        folderType = folderType
                                    )
                                )
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }

        return results.sortedWith(
            compareByDescending<CloudFileItem> { it.isJson }.thenBy { it.name.lowercase(Locale.GERMAN) }
        )
    }

    private fun downloadWebDavFile(
        config: CloudConfig,
        file: CloudFileItem,
        overrideSecret: String?
    ): String {
        val baseUrl = validateWebDavBaseUrl(config.webDavBaseUrl)
        val secret = resolveSecret(overrideSecret)
        val folderPath = when (file.folderType) {
            CloudFolderType.IMPORT -> config.importFolder
            CloudFolderType.EXPORT -> config.exportFolder
        }
        val safeName = sanitizeFilename(file.name)
        require(safeName.isNotBlank()) { "Ungültiger Dateiname." }

        val segments = sanitizeRelativeSegments(folderPath) + safeName
        val fileUrl = appendSegments(baseUrl, segments, trailingSlash = false)

        val request = buildWebDavRequest(
            url = fileUrl,
            method = "GET",
            username = config.username,
            secret = secret,
            body = null
        ).build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Download fehlgeschlagen (HTTP ${response.code}).")
            }
            return response.body?.string()
                ?: throw IllegalStateException("Leere Datei vom Cloud-Server erhalten.")
        }
    }

    private fun uploadBundleToWebDav(
        config: CloudConfig,
        bundle: ExportBundle,
        overrideSecret: String?
    ): CloudOperationResult {
        return runCatching {
            val baseUrl = validateWebDavBaseUrl(config.webDavBaseUrl)
            val secret = resolveSecret(overrideSecret)
            val exportSegments = sanitizeRelativeSegments(config.exportFolder)

            // Export-Ordner sicherstellen (Fehler ignorieren, falls bereits vorhanden)
            runCatching { createDirectoryHierarchy(baseUrl, exportSegments, config.username, secret) }

            var uploaded = 0
            for (localFile in bundle.files) {
                val safeName = sanitizeFilename(localFile.name)
                if (safeName.isBlank()) continue
                val fileUrl = appendSegments(baseUrl, exportSegments + safeName, trailingSlash = false)
                val mediaType = mediaTypeForFile(localFile)
                val bytes = localFile.readBytes()
                val req = buildWebDavRequest(
                    url = fileUrl,
                    method = "PUT",
                    username = config.username,
                    secret = secret,
                    body = bytes.toRequestBody(mediaType)
                ).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 201 && resp.code != 204) {
                        throw IllegalStateException("Upload von $safeName fehlgeschlagen (HTTP ${resp.code}).")
                    }
                    uploaded++
                }
            }
            CloudOperationResult(
                success = true,
                message = "$uploaded Export-Datei(en) erfolgreich in die Cloud hochgeladen.",
                transferredCount = uploaded
            )
        }.getOrElse { err ->
            CloudOperationResult(
                success = false,
                message = "Cloud-Upload fehlgeschlagen: ${err.message}"
            )
        }
    }

    // --- Android Storage Access Framework (Google Drive / OneDrive / Dropbox / Nextcloud App / Local Sync) ---

    private fun testSafFolders(config: CloudConfig): CloudOperationResult {
        if (!config.isConfigured) {
            return CloudOperationResult(
                success = false,
                message = "Bitte mindestens einen Import- oder Export-Ordner verknüpfen."
            )
        }
        val persisted = context.contentResolver.persistedUriPermissions
        val importOk = config.safImportTreeUri.isBlank() || persisted.any {
            it.uri.toString() == config.safImportTreeUri && it.isReadPermission
        }
        val exportOk = config.safExportTreeUri.isBlank() || persisted.any {
            it.uri.toString() == config.safExportTreeUri && it.isWritePermission
        }
        return if (importOk && exportOk) {
            CloudOperationResult(
                success = true,
                message = "Verknüpfte Cloud-/Geräte-Ordner sind aktiv und bereit."
            )
        } else {
            CloudOperationResult(
                success = false,
                message = "Ordner-Berechtigung abgelaufen. Bitte Ordner erneut auswählen."
            )
        }
    }

    private fun listSafFiles(
        config: CloudConfig,
        folderType: CloudFolderType
    ): List<CloudFileItem> {
        val treeUriString = when (folderType) {
            CloudFolderType.IMPORT -> config.safImportTreeUri
            CloudFolderType.EXPORT -> config.safExportTreeUri
        }
        if (treeUriString.isBlank()) return emptyList()

        val treeUri = Uri.parse(treeUriString)
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        val results = mutableListOf<CloudFileItem>()
        val formatter = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY)

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val childDocId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else childDocId
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val modifiedMs = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)

                results.add(
                    CloudFileItem(
                        id = docUri.toString(),
                        name = name,
                        sizeBytes = size,
                        lastModified = if (modifiedMs > 0L) formatter.format(Date(modifiedMs)) else "—",
                        folderType = folderType
                    )
                )
            }
        }

        return results.sortedWith(
            compareByDescending<CloudFileItem> { it.isJson }.thenBy { it.name.lowercase(Locale.GERMAN) }
        )
    }

    private fun downloadSafFile(file: CloudFileItem): String {
        val uri = Uri.parse(file.id)
        return context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
        } ?: throw IllegalStateException("Datei '${file.name}' konnte nicht geöffnet werden.")
    }

    private fun uploadBundleToSaf(
        config: CloudConfig,
        bundle: ExportBundle
    ): CloudOperationResult {
        return runCatching {
            if (config.safExportTreeUri.isBlank()) {
                return@runCatching CloudOperationResult(false, "Kein Export-Ordner ausgewählt.")
            }
            val treeUri = Uri.parse(config.safExportTreeUri)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)

            var written = 0
            for (localFile in bundle.files) {
                val safeName = sanitizeFilename(localFile.name)
                if (safeName.isBlank()) continue
                val mime = mimeTypeForFile(localFile)
                val createdUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    mime,
                    safeName
                ) ?: throw IllegalStateException("Datei '$safeName' konnte im Export-Ordner nicht erstellt werden.")

                context.contentResolver.openOutputStream(createdUri, "wt")?.use { out ->
                    out.write(localFile.readBytes())
                } ?: throw IllegalStateException("Schreibzugriff auf '$safeName' fehlgeschlagen.")
                written++
            }
            CloudOperationResult(
                success = true,
                message = "$written Datei(en) im Cloud-Export-Ordner abgelegt.",
                transferredCount = written
            )
        }.getOrElse { err ->
            CloudOperationResult(false, "Export in Cloud-Ordner fehlgeschlagen: ${err.message}")
        }
    }

    // --- Validation & Helpers ---

    private fun validateWebDavBaseUrl(rawUrl: String): HttpUrl {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Bitte zuerst eine WebDAV-Cloud-URL eingeben.")
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Ungültige Cloud-URL.")
        if (parsed.scheme != "https") {
            throw IllegalArgumentException("Aus Sicherheitsgründen muss die Cloud-URL mit https:// beginnen.")
        }
        return parsed
    }

    private fun resolveSecret(overrideSecret: String?): String =
        if (!overrideSecret.isNullOrEmpty()) overrideSecret else credentialStore.getCloudSecret()

    private fun buildWebDavRequest(
        url: HttpUrl,
        method: String,
        username: String,
        secret: String,
        body: okhttp3.RequestBody?
    ): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .method(method, body)
        if (username.isNotBlank() || secret.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(username.trim(), secret, Charsets.UTF_8))
        }
        return builder
    }

    private fun sanitizeRelativeSegments(rawPath: String): List<String> {
        return rawPath.split('/', '\\')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .map { seg -> seg.replace(Regex("""[\r\n\u0000]"""), "") }
            .filter { it.isNotEmpty() }
    }

    private fun sanitizeFilename(rawName: String): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base == "." || base == "..") return ""
        return base.replace(Regex("""[\r\n\u0000]"""), "")
    }

    private fun appendSegments(base: HttpUrl, segments: List<String>, trailingSlash: Boolean): HttpUrl {
        val builder = base.newBuilder()
        // Leere abschließende Segmente sauber entfernen
        val existing = base.pathSegments
        if (existing.isNotEmpty() && existing.last().isEmpty()) {
            builder.removePathSegment(existing.lastIndex)
        }
        segments.forEach { builder.addPathSegment(it) }
        if (trailingSlash) {
            builder.addPathSegment("")
        }
        return builder.build()
    }

    private fun mediaTypeForFile(file: File) = when {
        file.name.endsWith(".json", ignoreCase = true) -> jsonMediaType
        file.name.endsWith(".csv", ignoreCase = true) -> csvMediaType
        else -> textMediaType
    }

    private fun mimeTypeForFile(file: File) = when {
        file.name.endsWith(".json", ignoreCase = true) -> "application/json"
        file.name.endsWith(".csv", ignoreCase = true) -> "text/csv"
        else -> "text/plain"
    }
}
