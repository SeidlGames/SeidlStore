package eu.seidl.store.data

import eu.seidl.store.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Loads the catalogue from [BuildConfig.CATALOG_URL] (the raw file on GitHub; its CDN keeps a copy
 * for about five minutes, so a publish shows up within that time) and keeps the last good copy in
 * [StorePrefs], so the store opens with content even offline.
 */
class CatalogSource(private val prefs: StorePrefs) {
    /** The real catalogue, or in a debug build the URL set for testing (StorePrefs.debugCatalogUrl). */
    val url: String
        get() = (if (BuildConfig.DEBUG) prefs.debugCatalogUrl else null) ?: BuildConfig.CATALOG_URL

    /** The last catalogue that was fetched, or null before the first successful fetch. */
    fun cached(): Catalog? = prefs.catalogJson?.let { runCatching { Catalog.parse(it) }.getOrNull() }

    /** Fetches and parses the catalogue; on success it becomes the cached one. */
    suspend fun fetch(): Catalog = withContext(Dispatchers.IO) {
        val text = Http.getText(URL(url))
        val catalog = Catalog.parse(text)
        prefs.saveCatalog(text)
        catalog
    }
}

/** The one HTTP helper: plain HttpURLConnection, no library. */
object Http {
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    fun open(url: URL): HttpURLConnection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "SeidlStore/${BuildConfig.VERSION_NAME}")
        setRequestProperty("Accept-Encoding", "identity")
    }

    fun getText(url: URL): String {
        val connection = open(url)
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code for $url")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
