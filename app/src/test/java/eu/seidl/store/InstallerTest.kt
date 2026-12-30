package eu.seidl.store

import com.google.common.truth.Truth.assertThat
import eu.seidl.store.install.InstallEvents
import eu.seidl.store.install.Installer
import org.junit.After
import org.junit.Test

class InstallerTest {
    private val seidl = "aa"
    private val other = "bb"

    @Test
    fun `the release store trusts only its own certificate`() {
        assertThat(Installer.trusted(listOf(seidl), debug = false, own = seidl, catalog = seidl)).isTrue()
        assertThat(Installer.trusted(listOf(seidl), debug = false, own = seidl, catalog = null)).isTrue()
        assertThat(Installer.trusted(listOf(other), debug = false, own = seidl, catalog = other)).isFalse()
        assertThat(Installer.trusted(listOf(other), debug = false, own = null, catalog = null)).isFalse()
        assertThat(Installer.trusted(emptyList(), debug = false, own = seidl, catalog = seidl)).isFalse()
    }

    @Test
    fun `the debug store goes by the catalogue`() {
        assertThat(Installer.trusted(listOf(other), debug = true, own = seidl, catalog = other)).isTrue()
        assertThat(Installer.trusted(listOf(seidl), debug = true, own = seidl, catalog = other)).isFalse()
        assertThat(Installer.trusted(listOf(other), debug = true, own = seidl, catalog = null)).isTrue()
    }

    private val ended = ArrayList<String?>()

    @After
    fun reset() {
        InstallEvents.listener = null
    }

    @Test
    fun `the end of a superseded session is not reported`() {
        InstallEvents.listener = object : InstallEvents.Listener {
            override fun onWaitingForUser(packageName: String?) = Unit
            override fun onFinished(packageName: String?, outcome: Installer.Outcome) { ended += packageName }
        }
        InstallEvents.expect(1, "eu.seidl.habits")
        InstallEvents.supersede(1)
        InstallEvents.expect(2, "eu.seidl.habits")
        InstallEvents.finished(1, "eu.seidl.habits", Installer.Outcome.Failure(3, "abandoned"))
        assertThat(ended).isEmpty()
        InstallEvents.finished(2, null, Installer.Outcome.Success)
        assertThat(ended).containsExactly("eu.seidl.habits")
    }
}
