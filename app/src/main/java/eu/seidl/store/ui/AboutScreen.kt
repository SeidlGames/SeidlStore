package eu.seidl.store.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.seidl.store.BuildConfig
import eu.seidl.store.R
import eu.seidl.store.ui.common.Body
import eu.seidl.store.ui.common.Heading
import eu.seidl.store.ui.common.Page

/** What the store is, how it works, what leaves the phone, licences. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var showOfl by rememberSaveable { mutableStateOf(false) }
    val ofl = remember(showOfl) {
        if (showOfl) context.assets.open("licenses/OFL-Figtree.txt").bufferedReader().use { it.readText() } else ""
    }

    Page(stringResource(R.string.about), onBack, spacing = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The mark in its own colours (day / night resources), not tinted.
            Image(painterResource(R.drawable.ic_mark), null, modifier = Modifier.size(40.dp))
            Spacer(Modifier.size(12.dp))
            Column {
                // The Seidl family wordmark (tool/render_wordmark.py), 16 dp high, in its own colours.
                Image(
                    painterResource(R.drawable.wordmark),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                )
                Text(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Body(stringResource(R.string.about_intro))
        Heading(stringResource(R.string.about_how_title))
        Body(stringResource(R.string.about_how))
        Heading(stringResource(R.string.about_privacy_title))
        Body(stringResource(R.string.about_privacy))
        Heading(stringResource(R.string.about_source_title))
        Body(stringResource(R.string.about_source, BuildConfig.STORE_REPO))
        TextButton(onClick = {
            context.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.STORE_REPO}")))
        }) { Text(stringResource(R.string.about_open_source)) }
        Heading(stringResource(R.string.about_licenses_title))
        Body(stringResource(R.string.about_figtree))
        TextButton(onClick = { showOfl = !showOfl }) { Text(stringResource(R.string.about_show_license)) }
        if (showOfl) {
            Text(ofl, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
