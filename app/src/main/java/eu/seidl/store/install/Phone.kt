package eu.seidl.store.install

import android.content.Intent
import android.os.Build
import android.provider.Settings
import eu.seidl.store.BuildConfig
import eu.seidl.store.data.StorePrefs

/** What kind of phone this is, where it matters to the store. */
object Phone {
    /**
     * A Samsung phone. One UI's Automatische Sperre (Auto Blocker, on by default since One UI
     * 6.1.1) lets only the Galaxy Store and Google Play install apps; every other installer, this
     * store included, is blocked until the person turns it off. There is no exception list.
     */
    fun isSamsung(prefs: StorePrefs): Boolean =
        (BuildConfig.DEBUG && prefs.debugSamsung) || Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    /**
     * The page that holds the Automatische Sperre: One UI's "Security and privacy". Samsung
     * publishes no intent for the switch itself, so this is as close as the store can take the
     * person.
     */
    fun securityIntent(): Intent = Intent(Settings.ACTION_SECURITY_SETTINGS)
}
