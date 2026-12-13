package eu.seidl.store

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.seidl.store.install.AppVisibility
import eu.seidl.store.ui.AboutScreen
import eu.seidl.store.ui.DetailScreen
import eu.seidl.store.ui.HomeActions
import eu.seidl.store.ui.HomeScreen
import eu.seidl.store.ui.SettingsScreen
import eu.seidl.store.ui.StoreViewModel
import eu.seidl.store.ui.theme.SeidlStoreTheme

class MainActivity : ComponentActivity() {
    /** An app to show, from a `seidlstore://app/<package>` link, until the screen has taken it. */
    private val openPackage = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readIntent(intent)
        val container = appContainer
        setContent {
            SeidlStoreTheme {
                val vm: StoreViewModel = viewModel { StoreViewModel(application, container) }
                var screen by rememberSaveable { mutableStateOf(HOME) }
                var detail by rememberSaveable { mutableStateOf<String?>(null) }
                val requested = openPackage.value
                LaunchedEffect(requested) {
                    if (requested != null) {
                        detail = requested
                        screen = DETAIL
                        openPackage.value = null
                    }
                }
                when (screen) {
                    DETAIL -> detail?.let { DetailScreen(vm, it, onBack = { screen = HOME }) }
                    SETTINGS -> SettingsScreen(vm, onBack = { screen = HOME })
                    ABOUT -> AboutScreen(onBack = { screen = HOME })
                    else -> HomeScreen(
                        vm,
                        HomeActions(
                            onApp = { detail = it; screen = DETAIL },
                            onSettings = { screen = SETTINGS },
                            onAbout = { screen = ABOUT },
                        ),
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    /** `seidlstore://app/<package>` (from an app's update banner, see sdk/) opens that app. */
    private fun readIntent(intent: Intent?) {
        // Debug builds: `adb shell am start -n eu.seidl.store.debug/eu.seidl.store.MainActivity
        // --es catalog_url http://127.0.0.1:8765/apps.json` points the store at a test catalogue
        // (an empty value goes back to the real one). Kept until changed; used from the next
        // refresh on (the refresh icon, or a restart). See CLAUDE.md.
        if (BuildConfig.DEBUG && intent?.hasExtra(EXTRA_CATALOG_URL) == true) {
            appContainer.prefs.debugCatalogUrl = intent.getStringExtra(EXTRA_CATALOG_URL)?.takeIf { it.isNotBlank() }
        }
        // Debug builds: `--ez debug_samsung true` shows the Samsung texts (kept until changed),
        // `--es debug_block <package>` shows that row and the banner as after a blocked install.
        if (BuildConfig.DEBUG && intent != null) {
            if (intent.hasExtra(EXTRA_DEBUG_SAMSUNG)) appContainer.prefs.debugSamsung = intent.getBooleanExtra(EXTRA_DEBUG_SAMSUNG, false)
            intent.getStringExtra(EXTRA_DEBUG_BLOCK)?.let { appContainer.repository.debugSimulateBlock(it) }
        }
        val data = intent?.data ?: return
        if (data.scheme == SCHEME && data.host == HOST) {
            openPackage.value = data.lastPathSegment?.takeIf { it.isNotBlank() }
        }
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.inForeground = true
    }

    override fun onStop() {
        AppVisibility.inForeground = false
        super.onStop()
    }

    companion object {
        const val SCHEME = "seidlstore"
        const val HOST = "app"
        const val EXTRA_CATALOG_URL = "catalog_url"
        const val EXTRA_DEBUG_SAMSUNG = "debug_samsung"
        const val EXTRA_DEBUG_BLOCK = "debug_block"

        private const val HOME = "home"
        private const val DETAIL = "detail"
        private const val SETTINGS = "settings"
        private const val ABOUT = "about"
    }
}
