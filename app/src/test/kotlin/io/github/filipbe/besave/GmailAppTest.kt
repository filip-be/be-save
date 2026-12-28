package io.github.filipbe.besave

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.orders.DebugAppException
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

        gmail.failure = DebugAppException()
        tap("Connect Gmail")
        see("Gmail was not connected: This is the debug app, and Google knows only the released BeSave. Connect Gmail there.")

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
    fun `counts the emails, and goes on after Gmail refused`() {
        otherUserAdds(bankTransaction("89.99", "Allegro"), bankTransaction("20.00", "Allegro"), bankTransaction("9.99", "Allegro", currency = "EUR"))
        gmail.emails += Email("powiadomienia@allegro.pl", "89,99", TODAY.minusDays(2))
        gmail.emails += Email("powiadomienia@allegro.pl", "89,99", TODAY.minusDays(1))
        connect()

        gmail.requestsUntilRefusal = 2
        tap("Count the emails")
        see("The search stopped: Gmail answered 403 accessNotConfigured")
        see("Searched for 0 of 2 payments. Day 0 is the day of the payment.")

        gmail.requestsUntilRefusal = Int.MAX_VALUE
        tap("Go on")
        see("Searched for 2 of 2 payments. Day 0 is the day of the payment.")
        see("Allegro, money out")
        see("Payments by their emails from day −3 to +1\nNone: 1 · One: 0 · Several: 1")
        see("All emails from day −7 to +30, as day: emails\n0: 1 · +1: 1")
        assertTrue(phoneFolder.walk().filter { it.isFile }.none { "powiadomienia" in it.readText() })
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

    @Test
    fun `counts from the beginning in each mailbox`() {
        otherUserAdds(bankTransaction("89.99", "Allegro"), bankTransaction("20.00", "Allegro"))
        connect()

        gmail.requestsUntilRefusal = 2
        tap("Count the emails")
        see("Searched for 1 of 2 payments. Day 0 is the day of the payment.")
        gmail.requestsUntilRefusal = Int.MAX_VALUE
        tap("Disconnect Gmail")
        tap("Connect Gmail")
        seeNoCounts()

        // Disconnected in the middle of a search.
        val delay = CompletableDeferred<Unit>()
        gmail.delay = delay
        tap("Count the emails")
        see("Searched for 0 of 2 payments. Day 0 is the day of the payment.")
        tap("Disconnect Gmail")
        gmail.delay = null
        delay.complete(Unit)
        tap("Connect Gmail")
        seeNoCounts()

        gmail.allowed = false
        tap("Count the emails")
        see("The search stopped: Google has ended the permission to read your Gmail.")
        tap("Allow again")
        seeNoCounts()

        tap("Count the emails")
        see("Searched for 2 of 2 payments. Day 0 is the day of the payment.")
    }

    private fun seeNoCounts() {
        see("Count the emails")
        for (text in listOf("Searched for", "The search stopped")) screen.onNodeWithText(text, substring = true).assertDoesNotExist()
    }

    private fun connect() {
        open()
        openSettings()
        tap("Connect Gmail")
        see("Your Gmail is connected.")
    }

    private fun openSettings() {
        screen.onNodeWithContentDescription("More").performClick()
        tap("Settings")
    }

    private fun goBack() = screen.onNodeWithContentDescription("Back").performClick()

    private fun comeBackFromGoogle(result: Int, answer: Intent?) {
        val activity = shadowOf(screen.activity)
        val request = activity.nextStartedActivityForResult
        screen.runOnUiThread { activity.receiveResult(request.intent, result, answer) }
        screen.waitForIdle()
    }
}
