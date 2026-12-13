// Drop-in update check for a Seidl app ("update init"). Copy this file into the app (any package;
// change the package line), then at startup:
//
//     val update by produceState<SeidlStoreUpdate.Update?>(null) { value = SeidlStoreUpdate.check(context) }
//     SeidlStoreUpdateBanner(update, onOpen = { SeidlStoreUpdate.open(context, update) })
//
// It reads the Seidl Store catalogue at most once in CHECK_INTERVAL (cached in SharedPreferences),
// compares the catalogue's versionCode of this app with the installed one, and shows one quiet
// line when there is something newer. The line opens the app's page in Seidl Store
// (seidlstore://app/<package>), or the store's release page when the store is not installed.
// Needs INTERNET. No library beyond Compose Material 3; org.json is part of Android.
// Source: SeidlStore/sdk/android/SeidlStoreUpdate.kt (WORKFLOW.md, "The update banner").
package eu.seidl.store.sdk

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object SeidlStoreUpdate {
    const val CATALOG_URL = "https://raw.githubusercontent.com/SeidlGames/SeidlStore/main/catalog/apps.json"
    const val STORE_PACKAGE = "eu.seidl.store"
    const val STORE_RELEASES = "https://github.com/SeidlGames/SeidlStore/releases"

    /** How often the catalogue is read at most (the Store itself checks every six hours). */
    const val CHECK_INTERVAL = 6 * 60 * 60 * 1000L

    data class Update(val versionName: String, val versionCode: Long, val storeInstalled: Boolean)

    /**
     * The newer version in the catalogue, or null (up to date, offline, or checked recently and
     * nothing was new). Safe to call at every start; it does network work only after CHECK_INTERVAL.
     */
    suspend fun check(context: Context, force: Boolean = false): Update? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("seidl_store_update", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val installed = installedCode(context) ?: return@withContext null
        // The catalogue lists the release package; a debug build (".debug") checks the same entry.
        val releasePackage = context.packageName.removeSuffix(".debug")
        val entry: JSONObject? = if (!force && now - prefs.getLong("checked", 0L) < CHECK_INTERVAL) {
            prefs.getString("entry", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        } else {
            // Offline: nothing (and no "checked" stamp, so the next start tries again). Not in
            // the catalogue: remembered as null for CHECK_INTERVAL like any answer.
            val result = runCatching { fetchEntry(releasePackage) }
            if (result.isFailure) return@withContext null
            val fetched = result.getOrNull()
            prefs.edit().putLong("checked", now).putString("entry", fetched?.toString()).apply()
            fetched
        }
        val code = entry?.optLong("versionCode", 0L) ?: 0L
        if (code > installed) {
            Update(entry!!.optString("versionName", ""), code, storeInstalled(context))
        } else {
            null
        }
    }

    /** Opens the app's page in Seidl Store, or the store's downloads when it is not installed. */
    fun open(context: Context, update: Update?) {
        val intent = if (update?.storeInstalled != false) {
            Intent(Intent.ACTION_VIEW, Uri.parse("seidlstore://app/${context.packageName.removeSuffix(".debug")}"))
                .setPackage(STORE_PACKAGE)
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(STORE_RELEASES))
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(STORE_RELEASES)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    private fun installedCode(context: Context): Long? = runCatching {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0)).longVersionCode
    }.getOrNull()

    private fun storeInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(STORE_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        true
    }.getOrDefault(false)

    private fun fetchEntry(packageName: String): JSONObject? {
        val connection = (URL(CATALOG_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val apps = root.optJSONArray("apps") ?: return null
            for (i in 0 until apps.length()) {
                val app = apps.getJSONObject(i)
                if (app.optString("package") == packageName) return app
            }
            return null
        } finally {
            connection.disconnect()
        }
    }
}

/** One quiet line in the app's own colours: "Version 1.3.0 is available · Update". */
@Composable
fun SeidlStoreUpdateBanner(update: SeidlStoreUpdate.Update?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    if (update == null) return
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Version ${update.versionName}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(
            if (update.storeInstalled) "Update" else "Seidl Store",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
