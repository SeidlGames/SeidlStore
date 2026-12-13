package eu.seidl.store.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.seidl.store.R
import eu.seidl.store.data.AppRow
import eu.seidl.store.data.Progress
import eu.seidl.store.data.Status
import eu.seidl.store.ui.common.AppIcon
import eu.seidl.store.ui.common.Frame
import eu.seidl.store.ui.common.PillButton
import eu.seidl.store.ui.common.ProgressBar
import eu.seidl.store.ui.common.SeidlIcons
import eu.seidl.store.ui.theme.LocalStoreColors

class HomeActions(
    val onApp: (String) -> Unit,
    val onSettings: () -> Unit,
    val onAbout: () -> Unit,
)

/** The store: the Seidl apps in one list, with what the phone has and what is new. */
@Composable
fun HomeScreen(vm: StoreViewModel, actions: HomeActions) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }

    // Notifications are asked for once, at the first start; Settings can turn them on later.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onResume() }
    LaunchedEffect(Unit) {
        if (!vm.notificationsAsked) {
            vm.notificationsAsked = true
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Frame {
        TopBar(refreshing = state.refreshing, onRefresh = vm::refresh, actions = actions)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            state.catalogError?.let { error ->
                item {
                    Text(
                        errorText(error, vm.samsung),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
            if (state.blockedSince > 0L) {
                item {
                    BlockedBanner(
                        samsung = vm.samsung,
                        onOpen = { context.tryStart(vm.securityIntent()) },
                        onRetry = vm::retryAfterBlock,
                    )
                }
            }
            val updates = state.updates
            if (updates.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            pluralStringResource(R.plurals.updates_count, updates.size, updates.size),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (updates.size > 1 && updates.none { it.busy }) {
                            PillButton(stringResource(R.string.update_all), vm::updateAll, height = 36.dp)
                        }
                    }
                }
            }
            if (state.rows.isEmpty() && state.loadedOnce && !state.refreshing && state.catalogError == null) {
                item {
                    Text(
                        stringResource(R.string.catalog_empty),
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
                    )
                }
            }
            items(state.rows, key = { it.app.packageName }) { row ->
                AppLine(
                    row = row,
                    icon = vm.icon(row.app.packageName),
                    onOpen = { actions.onApp(row.app.packageName) },
                    onAction = {
                        when (row.status) {
                            Status.NOT_INSTALLED, Status.UPDATE -> vm.install(row.app.packageName)
                            Status.UP_TO_DATE -> vm.launchIntent(row.app.packageName)?.let { context.startActivity(it) }
                            Status.THIS_BUILD -> Unit
                        }
                    },
                    onDismissError = { vm.clearError(row.app.packageName) },
                    samsung = vm.samsung,
                )
            }
            item {
                Text(
                    if (state.lastCheck > 0) stringResource(R.string.checked_ago, ago(state.lastCheck, stringResource(R.string.just_now))) else stringResource(R.string.never_checked),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun TopBar(refreshing: Boolean, onRefresh: () -> Unit, actions: HomeActions) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The mark in its own colours (day / night resources), not tinted.
        Image(painterResource(R.drawable.ic_mark), null, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f),
        )
        if (refreshing) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
        } else {
            IconButton(onClick = onRefresh) { Icon(SeidlIcons.Refresh, stringResource(R.string.refresh)) }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(SeidlIcons.More, stringResource(R.string.more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, onClick = { menu = false; actions.onSettings() })
                DropdownMenuItem(text = { Text(stringResource(R.string.about)) }, onClick = { menu = false; actions.onAbout() })
            }
        }
    }
}

/**
 * The phone refused the last install (Samsung's Automatische Sperre, a policy): what to change,
 * the way to that setting on a Samsung phone, and "Try again" once it is changed.
 */
@Composable
private fun BlockedBanner(samsung: Boolean, onOpen: () -> Unit, onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.blocked_title), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(if (samsung) R.string.blocked_text_samsung else R.string.blocked_text),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row {
            if (samsung) {
                PillButton(stringResource(R.string.blocked_open), onOpen, height = 36.dp)
                Spacer(Modifier.width(10.dp))
            }
            PillButton(stringResource(R.string.try_again), onRetry, height = 36.dp, quiet = true)
        }
    }
}

/** One app: icon, name, status; a pill to install, update or open; the download bar while busy. */
@Composable
private fun AppLine(
    row: AppRow,
    icon: android.graphics.drawable.Drawable?,
    onOpen: () -> Unit,
    onAction: () -> Unit,
    onDismissError: () -> Unit,
    samsung: Boolean,
) {
    val colors = LocalStoreColors.current
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 4.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(row.app.name, icon, 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.app.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    if (row.status == Status.UPDATE && !row.busy) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(7.dp).clip(CircleShape).background(colors.update))
                    }
                }
                Text(statusText(row), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Spacer(Modifier.width(12.dp))
            if (!row.busy) {
                when (row.status) {
                    Status.NOT_INSTALLED -> PillButton(stringResource(R.string.install), onAction, height = 36.dp)
                    Status.UPDATE -> PillButton(stringResource(R.string.update), onAction, height = 36.dp)
                    Status.UP_TO_DATE -> PillButton(stringResource(R.string.open), onAction, height = 36.dp, quiet = true)
                    Status.THIS_BUILD -> Unit
                }
            }
        }
        val progress = row.progress
        if (progress is Progress.Downloading) {
            Spacer(Modifier.height(10.dp))
            ProgressBar(progress.fraction, Modifier.padding(start = 58.dp))
        }
        row.error?.let { error ->
            Spacer(Modifier.height(6.dp))
            Text(
                errorText(error, samsung),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 58.dp).clickable(onClick = onDismissError),
            )
        }
    }
}
