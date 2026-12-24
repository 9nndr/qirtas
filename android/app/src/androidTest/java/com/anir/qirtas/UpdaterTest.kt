package com.anir.qirtas

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.anir.qirtas.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The three states the update check must distinguish: up to date, a genuinely newer release, and
 * "could not check". A release without a stated versionCode or without an APK never counts as newer.
 */
@RunWith(AndroidJUnit4::class)
class UpdaterTest {

    private fun release(code: Int?, url: String? = "https://example.invalid/app.apk") =
        Updater.Release(tag = "v${code ?: 0}", versionCode = code, versionName = code?.toString(), apkUrl = url, notes = "")

    @Test
    fun sameVersionIsUpToDate() {
        val check = Updater.evaluate(21, "21", release(21))
        assertTrue(check is Updater.Check.UpToDate)
        assertEquals("21", (check as Updater.Check.UpToDate).current)
    }

    @Test
    fun olderInstalledBuildOffersTheNewerRelease() {
        val check = Updater.evaluate(20, "20", release(21))
        assertTrue(check is Updater.Check.Available)
        assertEquals("21", (check as Updater.Check.Available).version)
    }

    @Test
    fun newReleaseWithoutAVersionCodeIsNeverClaimed() {
        assertTrue(Updater.evaluate(20, "20", release(null)) is Updater.Check.Failed)
    }

    @Test
    fun releaseWithoutAnApkIsNeverClaimed() {
        assertTrue(Updater.evaluate(20, "20", release(21, url = null)) is Updater.Check.Failed)
    }

    @Test
    fun networkFailureIsNotAnUpdate() {
        assertTrue(Updater.evaluate(20, "20", null) is Updater.Check.Failed)
    }

    @Test(timeout = 60_000)
    fun theLiveCheckNeverClaimsAnUpdateForTheInstalledBuild() {
        val latest = Updater.latest()
        val check = Updater.evaluate(Updater.installedCode(), Updater.currentVersion(), latest)
        if (latest == null) {
            assertTrue(check is Updater.Check.Failed)
        } else {
            val remote = latest.versionCode
            if (remote != null && remote <= Updater.installedCode()) {
                assertTrue("installed ${Updater.installedCode()} vs remote $remote", check is Updater.Check.UpToDate)
            }
        }
    }
}
