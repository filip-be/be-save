package io.github.filipbe.besave.orders.trial

import io.github.filipbe.besave.Email
import io.github.filipbe.besave.FakeGmail
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.transactions.Direction
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GmailTrialTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val mailbox = FakeGmail()

    @After
    fun stop() = mailbox.close()

    @Test
    fun `counts by service, and only the expected days`() = runTest {
        val gmail = mailbox.on(folder.root).also { it.connect() }
        mailbox.emails += listOf(
            Email("powiadomienia@allegro.pl", "Zapłacono 89,99 zł", TODAY),
            Email("powiadomienia@allegro.pl", "Zapłacono 1 234,56 zł", TODAY.minusDays(3)),
            Email("powiadomienia@allegro.pl", "Wysłano 1234.56 zł", TODAY.plusDays(1)),
            Email("powiadomienia@allegro.pl", "Zapłacono 20,00 zł", TODAY.plusDays(2)),
            Email("sklep@buty.example", "Do zapłaty 129,00", TODAY.plusDays(14)),
            Email("info@payu.com", "Zwrot 80,00 PLN", TODAY.minusDays(14)),
            Email("info@payu.example", "Płatność 45,00 PLN", TODAY),
            Email("reklama@example.com", "Tylko 45,00", TODAY),
        )
        val waiting = listOf(
            bankTransaction("89.99", "Allegro", day = TODAY),
            bankTransaction("1234.56", "ALLEGRO SP Z O O", day = TODAY),
            bankTransaction("20.00", "Allegro", day = TODAY),
            bankTransaction("45.00", "PayU", day = TODAY),
            bankTransaction("129.00", "ABC SP. Z O.O.", day = TODAY),
            bankTransaction("80.00", "PayU", Direction.In, TODAY),
        )

        val found = waiting.map { gmail.findEmailsFor(it) }

        assertEquals(
            listOf(
                EmailCount(Kind("Allegro", Direction.Out), none = 1, one = 1, several = 1, mapOf(-3 to 1, 0 to 1, 1 to 1, 2 to 1), fromOthers = 0),
                EmailCount(Kind("PayU", Direction.Out), none = 1, one = 0, several = 0, emptyMap(), fromOthers = 1),
                EmailCount(Kind("PayU", Direction.In), none = 0, one = 1, several = 0, mapOf(-14 to 1), fromOthers = 0),
                EmailCount(Kind(null, Direction.Out), none = 0, one = 1, several = 0, mapOf(14 to 1), fromOthers = 0),
            ),
            count(found),
        )
        assertTrue(mailbox.searches.filter { "129,00" in it }.none { "from:" in it })
    }
}
