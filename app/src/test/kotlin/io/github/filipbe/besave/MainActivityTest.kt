package io.github.filipbe.besave

import android.app.Application
import android.content.Intent
import android.content.Intent.ACTION_VIEW
import android.content.Intent.CATEGORY_BROWSABLE
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.filipbe.besave.banks.BANK_REDIRECT
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    @Test
    fun `opens when a bank's page leads back, also if nobody waits for it`() {
        val back = Intent(ACTION_VIEW, "$BANK_REDIRECT?state=unknown&code=1".toUri()).addCategory(CATEGORY_BROWSABLE)
        val app = ApplicationProvider.getApplicationContext<Application>()

        assertEquals(MainActivity::class.java.name, back.resolveActivity(app.packageManager)?.className)
        ActivityScenario.launch<MainActivity>(back.setPackage(app.packageName)).use { }
    }
}
