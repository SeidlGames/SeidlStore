package eu.seidl.store.ui

import android.content.Context
import android.content.Intent
import android.util.Log
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import eu.seidl.store.R
import eu.seidl.store.data.AppRow
import eu.seidl.store.data.Progress
import eu.seidl.store.data.Status
import eu.seidl.store.data.StoreError
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The language the UI is in ("en" or "de"), for the catalogue's texts. */
@Composable
fun uiLanguage(): String = LocalContext.current.resources.configuration.locales[0].language

fun uiLocale(context: Context): Locale = context.resources.configuration.locales[0]

/** The row's second line: what the phone has against the catalogue. */
@Composable
fun statusText(row: AppRow): String {
    val context = LocalContext.current
    val progress = row.progress
    if (progress != null) {
        return when (progress) {
            is Progress.Downloading -> stringResource(R.string.downloading, (progress.fraction * 100).toInt())
            Progress.Installing -> stringResource(R.string.installing)
            Progress.WaitingForUser -> stringResource(R.string.waiting_user)
        }
    }
    return when (row.status) {
        Status.THIS_BUILD -> stringResource(R.string.status_this_build, row.app.versionName)
        Status.NOT_INSTALLED -> stringResource(R.string.status_not_installed, size(context, row.app.size))
        Status.UPDATE -> stringResource(R.string.status_update, row.installed?.versionName ?: "", row.app.versionName)
        Status.UP_TO_DATE -> stringResource(R.string.status_installed, row.installed?.versionName ?: row.app.versionName)
    }
}

/** The error's sentence; [samsung] names the Automatische Sperre for a blocked install. */
@Composable
fun errorText(error: StoreError, samsung: Boolean = false): String = stringResource(
    when (error) {
        StoreError.NETWORK -> R.string.error_network
        StoreError.CATALOG -> R.string.error_catalog
        StoreError.DOWNLOAD -> R.string.error_download
        StoreError.CHECKSUM -> R.string.error_checksum
        StoreError.SIGNER -> R.string.error_signer
        StoreError.INSTALL -> R.string.error_install
        StoreError.BLOCKED -> if (samsung) R.string.error_blocked_samsung else R.string.error_blocked
        StoreError.NOT_ALLOWED -> R.string.error_not_allowed
    },
)

fun size(context: Context, bytes: Long): String =
    if (bytes > 0) Formatter.formatShortFileSize(context, bytes) else ""

/** "5 min. ago" in the phone's language; [justNow] under a minute, where the system would say "0 minutes ago". */
fun ago(millis: Long, justNow: CharSequence): CharSequence {
    val now = System.currentTimeMillis()
    return if (now - millis < DateUtils.MINUTE_IN_MILLIS) justNow
    else DateUtils.getRelativeTimeSpanString(millis, now, DateUtils.MINUTE_IN_MILLIS)
}

/** An ISO date from the catalogue as a medium local date; the text itself when it is not one. */
fun localDate(iso: String, locale: Locale): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
}.getOrDefault(iso)

/** Starts an activity that may not exist on this phone (a settings page, a browser) without crashing. */
fun Context.tryStart(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: Exception) {
        Log.w("SeidlStore", "No activity for $intent", e)
    }
}
