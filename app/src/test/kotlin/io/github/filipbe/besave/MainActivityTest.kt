package io.github.filipbe.besave

import android.app.Application
import android.content.Intent
import android.content.Intent.ACTION_VIEW
import android.content.Intent.CATEGORY_BROWSABLE
import android.content.pm.PackageManager
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.filipbe.besave.banks.BANK_REDIRECT
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    /** GitHub Pages serves the folder docs. */
    private val loginPage = File("../docs/${BANK_REDIRECT.removePrefix("https://filip-be.github.io/be-save/")}")

    @Test
    fun `opens when the page after a bank's login leads back, also if nobody waits for it`() {
        val link = Regex("""<a href="([^"]*)"""").find(loginPage.readText())!!.groupValues[1]
        val back = Intent(ACTION_VIEW, "$link?state=unknown&code=1".toUri()).addCategory(CATEGORY_BROWSABLE)
        val app = ApplicationProvider.getApplicationContext<Application>()

        assertEquals(MainActivity::class.java.name, back.resolveActivity(app.packageManager)?.className)
        ActivityScenario.launch<MainActivity>(back.setPackage(app.packageName)).use { }
    }

    /** ML Kit sends its statistics through it. */
    @Test
    fun `has nothing that would send statistics to Google`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val services = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SERVICES).services.orEmpty()

        assertEquals(emptyList<String>(), services.map { it.name }.filter { "TransportBackendDiscovery" in it })
        assertTrue("The test looks at the right place", services.any { "mlkit" in it.name })
    }
}
