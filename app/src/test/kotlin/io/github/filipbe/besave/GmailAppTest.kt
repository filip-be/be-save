package io.github.filipbe.besave

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.ledger.NoConnectionException
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Gmail as a User sees it. */
@Config(qualifiers = "w411dp-h3000dp")
class GmailAppTest : WholeAppTest() {
    @Test
    fun `connects Gmail on Google's page, also after giving up once`() {
        val googlesPage = Intent("google.page")
        gmail.page = PendingIntent.getActivity(screen.activity, 0, googlesPage, PendingIntent.FLAG_IMMUTABLE)
        open()
        openSettings()

        tap("Connect Gmail")
        comeBackFromGoogle(Activity.RESULT_CANCELED, null)
        see("Gmail was not connected.")

        tap("Connect Gmail")
        comeBackFromGoogle(Activity.RESULT_OK, Intent())
        see("Your Gmail is connected.")
        screen.onNodeWithText("Gmail was not connected.").assertDoesNotExist()

        openAgain()
        openSettings()
        see("Your Gmail is connected.")
    }

    @Test
    fun `says why it cannot connect`() {
        open()
        openSettings()

        gmail.failure = NoConnectionException(Exception())
        tap("Connect Gmail")
        see("Gmail was not connected: No connection")
    }

    @Test
    fun `asks again when Google has ended the permission`() {
        connect()
        gmail.allowed = false
        openAgain()
        openSettings()

        see("Google has ended the permission to read your Gmail.")
        tap("Allow again")
        see("Your Gmail is connected.")
    }

    @Test
    fun `disconnects`() {
        connect()
        tap("Disconnect Gmail")
        see("Connect Gmail")
        assertEquals(listOf("anna@gmail.example"), gmail.revoked)

        tap("Connect Gmail")
        gmail.failure = NoConnectionException(Exception())
        tap("Disconnect Gmail")
        see("Connect Gmail")
        seePart("the permission at Google remains (No connection)")
    }

    @Test
    fun `signing out disconnects Gmail too`() {
        connect()
        goBack()
        signOut()
        tap("Sign out")
        see("Sign in with Google")
        assertEquals(listOf("anna@gmail.example"), gmail.revoked)

        tap("Sign in with Google")
        openSettings()
        see("Connect Gmail")
    }

    @Test
    fun `does not say that Gmail is connected if it cannot be checked`() {
        connect()
        for ((failure, reason) in listOf(NoConnectionException(Exception()) to "No connection", IOException("10: ") to "10: ")) {
            gmail.failure = failure
            openAgain()
            openSettings()
            see("BeSave could not find out whether your Gmail is still connected: $reason")
            screen.onNodeWithText("Your Gmail is connected.").assertDoesNotExist()
        }
        gmail.failure = null
        gmail.requestsUntilRefusal = 0
        openAgain()
        openSettings()
        see("BeSave could not find out whether your Gmail is still connected: Gmail answered 403 accessNotConfigured")
    }

    private fun connect() {
        open()
        openSettings()
        tap("Connect Gmail")
        see("Your Gmail is connected.")
    }

    private fun comeBackFromGoogle(result: Int, answer: Intent?) {
        val activity = shadowOf(screen.activity)
        val request = activity.nextStartedActivityForResult
        screen.runOnUiThread { activity.receiveResult(request.intent, result, answer) }
        screen.waitForIdle()
    }
}
