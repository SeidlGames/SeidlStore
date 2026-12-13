package eu.seidl.store.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Downloads an app's APK into the cache and checks it against the catalogue's SHA-256. A file
 * that is already there and matches is used as it is (a retry costs nothing).
 */
class Downloader(context: Context) {
    private val dir = File(context.cacheDir, "apk")

    class ChecksumMismatch : IOException("The download did not match the catalogue")

    fun fileFor(app: CatalogApp): File = File(dir, "${app.packageName}-${app.versionCode}.apk")

    /** The APK of [app], verified. [onProgress] gets 0..1 while downloading. */
    suspend fun download(app: CatalogApp, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val target = fileFor(app)
        if (target.exists() && sha256(target) == app.sha256) {
            onProgress(1f)
            return@withContext target
        }
        val partial = File(dir, target.name + ".part")
        val connection = Http.open(URL(app.url))
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: app.size
            val digest = MessageDigest.getInstance("SHA-256")
            connection.inputStream.use { input ->
                partial.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        read += n
                        if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            val hash = digest.digest().toHex()
            if (hash != app.sha256) {
                partial.delete()
                throw ChecksumMismatch()
            }
            if (!partial.renameTo(target)) throw IOException("Could not keep the download")
            onProgress(1f)
            target
        } finally {
            connection.disconnect()
        }
    }

    /** Drops downloads of other versions of the catalogue's apps (and anything unknown). */
    fun cleanup(catalog: Catalog) {
        val keep = catalog.apps.map { fileFor(it).name }.toSet()
        dir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
    }

    companion object {
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().toHex()
        }

        fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    }
}
