package eu.seidl.store.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.seidl.store.R
import eu.seidl.store.ui.common.Heading
import eu.seidl.store.ui.common.Page
import eu.seidl.store.ui.common.StatusLine
import eu.seidl.store.ui.common.SwitchLine

/** Two switches and the two things Android has to allow. */
@Composable
fun SettingsScreen(vm: StoreViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val settings by vm.settings.collectAsStateWithLifecycle()
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }

    Page(stringResource(R.string.settings), onBack, spacing = 8.dp) {
        Heading(stringResource(R.string.settings_updates))
        SwitchLine(
            stringResource(R.string.settings_check_title),
            stringResource(R.string.settings_check_text),
            settings.backgroundCheck,
            vm::setBackgroundCheck,
        )
        SwitchLine(
            stringResource(R.string.settings_auto_title),
            stringResource(R.string.settings_auto_text),
            settings.autoInstall && settings.backgroundCheck,
            vm::setAutoInstall,
        )

        Heading(stringResource(R.string.settings_android))
        StatusLine(
            stringResource(R.string.settings_unknown_title),
            stringResource(if (permissions.canInstall) R.string.settings_unknown_allowed else R.string.settings_unknown_blocked),
            if (permissions.canInstall) null else stringResource(R.string.allow),
        ) { context.tryStart(vm.unknownSourcesIntent()) }
        StatusLine(
            stringResource(R.string.settings_notify_title),
            stringResource(if (permissions.notifications) R.string.settings_notify_allowed else R.string.settings_notify_blocked),
            if (permissions.notifications) null else stringResource(R.string.turn_on),
        ) { context.tryStart(vm.notificationSettingsIntent()) }
        if (vm.samsung) {
            // One UI's Automatische Sperre blocks every installer but Samsung's and Google's; the
            // store cannot read its state, so this only says what it means and opens its page.
            StatusLine(
                stringResource(R.string.settings_blocker_title),
                stringResource(R.string.settings_blocker_text),
                stringResource(R.string.open),
            ) { context.tryStart(vm.securityIntent()) }
        }
    }
}
