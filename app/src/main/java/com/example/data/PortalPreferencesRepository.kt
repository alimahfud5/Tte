package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.portalDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "akses_tte_prefs"
)

class PortalPreferencesRepository(private val context: Context) {

    private object Keys {
        val DESKTOP_MODE_DEFAULT = booleanPreferencesKey("desktop_mode_default")
        val OPEN_EXTERNAL_IN_BROWSER = booleanPreferencesKey("open_external_in_browser")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val BOOKMARKS_JSON = stringPreferencesKey("bookmarks_json")
        val DOWNLOADS_JSON = stringPreferencesKey("downloads_json")
    }

    val preferencesFlow: Flow<PortalPreferences> = context.portalDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            PortalPreferences(
                desktopModeDefault = prefs[Keys.DESKTOP_MODE_DEFAULT] ?: false,
                openExternalInBrowser = prefs[Keys.OPEN_EXTERNAL_IN_BROWSER] ?: true,
                dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: false,
                bookmarks = parseBookmarks(prefs[Keys.BOOKMARKS_JSON]),
                downloads = parseDownloads(prefs[Keys.DOWNLOADS_JSON])
            )
        }

    suspend fun setDesktopModeDefault(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.DESKTOP_MODE_DEFAULT] = enabled }
    }

    suspend fun setOpenExternalInBrowser(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.OPEN_EXTERNAL_IN_BROWSER] = enabled }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.portalDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun addBookmark(bookmark: PortalBookmark) {
        context.portalDataStore.edit { prefs ->
            val current = parseBookmarks(prefs[Keys.BOOKMARKS_JSON]).toMutableList()
            current.removeAll { it.url == bookmark.url }
            current.add(0, bookmark)
            prefs[Keys.BOOKMARKS_JSON] = serializeBookmarks(current.take(20))
        }
    }

    suspend fun removeBookmark(bookmarkId: String) {
        context.portalDataStore.edit { prefs ->
            val current = parseBookmarks(prefs[Keys.BOOKMARKS_JSON])
                .filterNot { it.id == bookmarkId }
            prefs[Keys.BOOKMARKS_JSON] = serializeBookmarks(current)
        }
    }

    suspend fun addDownload(document: DownloadedDocument) {
        context.portalDataStore.edit { prefs ->
            val current = parseDownloads(prefs[Keys.DOWNLOADS_JSON]).toMutableList()
            current.add(0, document)
            prefs[Keys.DOWNLOADS_JSON] = serializeDownloads(current.take(40))
        }
    }

    suspend fun clearDownloads() {
        context.portalDataStore.edit { prefs ->
            prefs.remove(Keys.DOWNLOADS_JSON)
        }
    }

    private fun parseBookmarks(raw: String?): List<PortalBookmark> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        PortalBookmark(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            url = obj.getString("url"),
                            createdAtMillis = obj.getLong("createdAtMillis")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeBookmarks(items: List<PortalBookmark>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("createdAtMillis", item.createdAtMillis)
                }
            )
        }
        return array.toString()
    }

    private fun parseDownloads(raw: String?): List<DownloadedDocument> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        DownloadedDocument(
                            downloadId = obj.getLong("downloadId"),
                            fileName = obj.getString("fileName"),
                            mimeType = obj.optString("mimeType", "application/pdf"),
                            sourceUrl = obj.optString("sourceUrl", ""),
                            timestampMillis = obj.getLong("timestampMillis"),
                            localUriString = obj.optString("localUriString").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeDownloads(items: List<DownloadedDocument>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("downloadId", item.downloadId)
                    put("fileName", item.fileName)
                    put("mimeType", item.mimeType)
                    put("sourceUrl", item.sourceUrl)
                    put("timestampMillis", item.timestampMillis)
                    put("localUriString", item.localUriString ?: "")
                }
            )
        }
        return array.toString()
    }
}
