package eu.seidl.store

import eu.seidl.store.install.InstallFailure
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallFailureTest {
    private val blocked = 2       // PackageInstaller.STATUS_FAILURE_BLOCKED
    private val generic = 1       // PackageInstaller.STATUS_FAILURE
    private val invalid = 4       // PackageInstaller.STATUS_FAILURE_INVALID

    @Test
    fun `the blocked status is a block whatever the message`() {
        assertTrue(InstallFailure.isBlocked(blocked, null))
        assertTrue(InstallFailure.isBlocked(blocked, "INSTALL_FAILED_USER_RESTRICTED"))
    }

    @Test
    fun `a verifier's refusal is a block even under another status`() {
        assertTrue(InstallFailure.isBlocked(generic, "INSTALL_FAILED_VERIFICATION_FAILURE: Auto Blocker"))
        assertTrue(InstallFailure.isBlocked(invalid, "Installation blocked by policy"))
    }

    @Test
    fun `ordinary failures are not blocks`() {
        assertFalse(InstallFailure.isBlocked(generic, null))
        assertFalse(InstallFailure.isBlocked(generic, "INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match"))
        assertFalse(InstallFailure.isBlocked(invalid, "INSTALL_FAILED_VERSION_DOWNGRADE"))
        assertFalse(InstallFailure.isBlocked(3, "INSTALL_FAILED_ABORTED: user cancelled"))
    }
}
