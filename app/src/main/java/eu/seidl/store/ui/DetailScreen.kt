package eu.seidl.store.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.seidl.store.R
import eu.seidl.store.data.Progress
import eu.seidl.store.data.Status
import eu.seidl.store.ui.common.AppIcon
import eu.seidl.store.ui.common.Body
import eu.seidl.store.ui.common.Heading
import eu.seidl.store.ui.common.Page
import eu.seidl.store.ui.common.PillButton
import eu.seidl.store.ui.common.ProgressBar

/** One app: what it is, what is new, and the one button. */
@Composable
fun DetailScreen(vm: StoreViewModel, packageName: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val state by vm.state.collectAsStateWithLifecycle()
    val row = state.rows.firstOrNull { it.app.packageName == packageName }
    val context = LocalContext.current
    val language = uiLanguage()

    Page(row?.app?.name ?: stringResource(R.string.app_name), onBack, spacing = 10.dp) {
        if (row == null) {
            Body(stringResource(R.string.app_unknown))
            return@Page
        }
        val app = row.app
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            AppIcon(app.name, vm.icon(app.packageName), 56.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(app.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(statusText(row), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val progress = row.progress
        if (progress is Progress.Downloading) {
            ProgressBar(progress.fraction, Modifier.padding(top = 4.dp))
        }
        row.error?.let { Text(errorText(it, vm.samsung), fontSize = 14.sp, color = MaterialTheme.colorScheme.error) }
        if (!row.busy) {
            when (row.status) {
                Status.NOT_INSTALLED -> PillButton(stringResource(R.string.install), { vm.install(app.packageName) }, Modifier.fillMaxWidth())
                Status.UPDATE -> PillButton(stringResource(R.string.update_to, app.versionName), { vm.install(app.packageName) }, Modifier.fillMaxWidth())
                Status.UP_TO_DATE -> PillButton(
                    stringResource(R.string.open),
                    { vm.launchIntent(app.packageName)?.let { context.startActivity(it) } },
                    Modifier.fillMaxWidth(),
                    quiet = true,
                )
                Status.THIS_BUILD -> Unit
            }
        }
        val summary = app.summary(language)
        if (summary.isNotBlank()) Body(summary)

        val changelog = app.changelog(language)
        if (changelog.isNotBlank()) {
            Heading(stringResource(R.string.whats_new, app.versionName))
            Body(changelog)
        }

        Heading(stringResource(R.string.details))
        Detail(stringResource(R.string.version), "${app.versionName} (${app.versionCode})")
        row.installed?.let { Detail(stringResource(R.string.installed_version), "${it.versionName} (${it.versionCode})") }
        if (app.size > 0) Detail(stringResource(R.string.size), size(context, app.size))
        if (app.released.isNotBlank()) Detail(stringResource(R.string.released), localDate(app.released, uiLocale(context)))
        Detail(stringResource(R.string.package_name), app.packageName)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(120.dp))
        Text(value, fontSize = 15.sp)
    }
}
