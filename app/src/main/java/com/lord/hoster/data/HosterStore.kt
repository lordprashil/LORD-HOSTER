package com.lord.hoster.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import com.lord.hoster.server.ServerState

/** Whether the chosen website folder can currently be read. */
enum class FolderState { NONE, READY, LOST }

/**
 * App-wide observable state. HosterPrefs (SharedPreferences) remains the persisted source of truth;
 * this class mirrors it into Compose state so the UI updates immediately.
 *
 * Each observable value is held in a private backing property and exposed through a read-only
 * public getter. Writes go only through the public setter functions below. A `var ... private set`
 * would generate a JVM setter (for example setPort(I)V or setRefreshSeconds(I)V) that clashes with
 * the public setter functions of the same name.
 */
class HosterStore(private val context: Context) {

    private val prefs = HosterPrefs(context)

    val status = ServerState.status

    private var _rootUri by mutableStateOf<Uri?>(prefs.rootUri?.let(Uri::parse))
    val rootUri: Uri? get() = _rootUri

    private var _folderName by mutableStateOf("")
    val folderName: String get() = _folderName

    private var _folderState by mutableStateOf(FolderState.NONE)
    val folderState: FolderState get() = _folderState

    private var _port by mutableIntStateOf(prefs.port)
    val port: Int get() = _port

    private var _refreshSeconds by mutableIntStateOf(prefs.refreshSeconds)
    val refreshSeconds: Int get() = _refreshSeconds

    private var _stopWhenAppClosed by mutableStateOf(prefs.stopWhenAppClosed)
    val stopWhenAppClosed: Boolean get() = _stopWhenAppClosed

    init {
        _folderName = nameOf(_rootUri)
        refreshFolderState()
    }

    /**
     * Stores the folder chosen in the SAF picker with a persistable read grant, so it
     * survives restarts. The website is read in place and never copied.
     */
    fun selectFolder(uri: Uri) {
        val previous = _rootUri
        try {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // The provider refused a persistent grant; folderState will report LOST below.
        }
        if (previous != null && previous != uri) releaseQuietly(previous)

        prefs.rootUri = uri.toString()
        _rootUri = uri
        _folderName = nameOf(uri)
        refreshFolderState()
    }

    /** Re-checks the folder. Call on resume, since the user may have changed permissions or moved the folder. */
    fun refreshFolderState() {
        val uri = _rootUri
        _folderState = when {
            uri == null -> FolderState.NONE
            isReadable(uri) -> FolderState.READY
            else -> FolderState.LOST
        }
    }

    fun setPort(value: Int): Boolean {
        if (value !in HosterPrefs.MIN_PORT..HosterPrefs.MAX_PORT) return false
        prefs.port = value
        _port = value
        return true
    }

    fun setRefreshSeconds(value: Int) {
        prefs.refreshSeconds = value
        _refreshSeconds = value
    }

    fun setStopWhenAppClosed(value: Boolean) {
        prefs.stopWhenAppClosed = value
        _stopWhenAppClosed = value
    }

    private fun isReadable(uri: Uri): Boolean {
        val granted = try {
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        } catch (_: SecurityException) {
            false
        }
        if (!granted) return false
        return try {
            DocumentFile.fromTreeUri(context, uri)?.let { it.exists() && it.canRead() } == true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun nameOf(uri: Uri?): String {
        if (uri == null) return ""
        return try {
            DocumentFile.fromTreeUri(context, uri)?.name.orEmpty()
        } catch (_: SecurityException) {
            ""
        }
    }

    private fun releaseQuietly(uri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }
}
