package io.github.filipbe.besave.ledger.syncing

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.categories.starterLedger
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.RemoteFiles
import io.github.filipbe.besave.ledger.UpdateNeededException
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.manualentry.deleteExpense
import io.github.filipbe.besave.transactions.manualentry.editExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import java.io.File
import java.io.IOException
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SyncTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val remoteFolder by lazy { folder.newFolder() }
    private val remote by lazy { LocalFolder(remoteFolder) }
    private val mine by lazy { newPhone() }
    private val theirs by lazy { newPhone() }

    private val expense = expense("50.00")

    // @id:categories/managing-categories/starts-with-a-ready-list
    @Test
    fun `phones that start a new Ledger share one list of Categories`() = runTest {
        sync(mine, remote)
        sync(theirs, remote)
        sync(mine, remote)

        for (phone in listOf(mine, theirs)) {
            assertEquals(starterLedger, phone.ledger)
            assertEquals(22, phone.ledger.categories.size)
        }
    }

    // @id:ledger/syncing/shows-changes-from-other-users
    @Test
    fun `brings in what other Users added`() = runTest {
        theirs.add(expense)
        sync(theirs, remote)

        sync(mine, remote)

        assertEquals(expense, mine.ledger.expenses[expense.id])
    }

    // @id:ledger/syncing/new-phone-gets-the-whole-ledger
    @Test
    fun `gives a new phone everything`() = runTest {
        val months = (0L until 24).map { TODAY.minusMonths(it) }
        val expenses = months.map { expense("10.00", it, savedAt = it.atStartOfDay().toInstant(ZoneOffset.UTC)) }
        theirs.add(Ledger(expenseVersions = expenses.toSet()))
        sync(theirs, remote)

        sync(mine, remote)

        assertEquals(24, mine.ledger.expenses.size)
        assertEquals(theirs.ledger, mine.ledger)
    }

    // @id:ledger/syncing/keeps-additions-from-everyone
    @Test
    fun `keeps additions of phones that sync at the same moment`() = runTest {
        mine.add(expense("10.00"))
        theirs.add(expense("20.00"))

        // The other phone syncs right after mine has listed the files, so my first write is refused.
        var interrupted = false
        sync(mine, object : RemoteFiles by remote {
            override suspend fun list() = remote.list().also {
                if (!interrupted) sync(theirs, remote)
                interrupted = true
            }
        })
        sync(theirs, remote)

        assertEquals(2, mine.ledger.expenses.size)
        assertEquals(mine.ledger, theirs.ledger)
    }

    // @id:ledger/syncing/latest-edit-wins
    @Test
    fun `lets the latest edit win, whoever syncs first`() = inBothOrders { mine, theirs, syncAll ->
        share(expense, theirs, mine)
        theirs.add(theirs.ledger.editExpense(expense, expense.toDraft().copy(amount = "60"), "Ben", NOON))
        val myDraft = expense.toDraft().copy(date = TODAY.minusDays(3))
        mine.add(mine.ledger.editExpense(expense, myDraft, "Anna", NOON.plusSeconds(1)))

        syncAll()

        for (phone in listOf(mine, theirs)) {
            val shown = phone.ledger.expenses.values.single()
            assertEquals("50.00", shown.amountPLN.toString())
            assertEquals(TODAY.minusDays(3), shown.date)
        }
    }

    // @id:ledger/syncing/deleting-counts-as-an-edit
    @Test
    fun `lets a deletion win over an earlier edit`() = inBothOrders { mine, theirs, syncAll ->
        share(expense, theirs, mine)
        theirs.add(theirs.ledger.editExpense(expense, expense.toDraft().copy(amount = "60"), "Ben", NOON))
        mine.add(mine.ledger.deleteExpense(expense, "Anna", NOON.plusSeconds(1)))

        syncAll()

        for (phone in listOf(mine, theirs)) assertTrue(phone.ledger.expenses.isEmpty())
    }

    // @id:ledger/syncing/deleting-counts-as-an-edit
    @Test
    fun `lets an edit win over an earlier deletion`() = inBothOrders { mine, theirs, syncAll ->
        share(expense, theirs, mine)
        theirs.add(theirs.ledger.deleteExpense(expense, "Ben", NOON))
        mine.add(mine.ledger.editExpense(expense, expense.toDraft().copy(amount = "60"), "Anna", NOON.plusSeconds(1)))

        syncAll()

        for (phone in listOf(mine, theirs)) assertEquals("60.00", phone.ledger.expenses.values.single().amountPLN.toString())
    }

    // @id:ledger/syncing/failed-sync-loses-nothing
    @Test
    fun `keeps changes when a sync fails at any point`() = runTest {
        val phoneFolder = folder.newFolder()
        val phone = PhoneLedger(phoneFolder)
        phone.add(expense)

        // The first file arrives, the second does not.
        var writes = 0
        val failing = object : RemoteFiles by remote {
            override suspend fun write(name: String, content: String, replaces: String?) =
                if (writes++ == 0) remote.write(name, content, replaces) else throw IOException("connection lost")
        }
        assertFails<IOException> { sync(phone, failing) }

        val reopened = PhoneLedger(phoneFolder).apply { open() }
        assertEquals(phone.ledger, reopened.ledger)
        assertEquals(1, reopened.waiting.size)

        sync(reopened, remote)
        assertEquals(0, reopened.waiting.size)
        sync(theirs, remote)
        assertEquals(expense, theirs.ledger.expenses[expense.id])
    }

    // @id:ledger/syncing/outdated-app-asks-for-update
    @Test
    fun `writes nothing once another User has a newer app`() = runTest {
        share(expense)
        mine.add(expense("10.00"))
        val newer = File(remoteFolder, "transactions-2026-12.json")
        newer.writeText("""{"formatVersion":99,"receipts":["new"]}""")
        val before = remote.list()

        assertFails<UpdateNeededException> { sync(mine, remote) }

        assertEquals(before, remote.list())
        assertEquals(1, mine.waiting.size)
        assertEquals(2, mine.ledger.expenses.size)
    }

    @Test
    fun `recovers when the answer to a write gets lost`() = runTest {
        mine.add(expense)
        assertFails<IOException> {
            sync(mine, object : RemoteFiles by remote {
                override suspend fun write(name: String, content: String, replaces: String?): String? {
                    remote.write(name, content, replaces)
                    throw IOException("connection lost")
                }
            })
        }

        sync(mine, remote)

        assertEquals(0, mine.waiting.size)
        assertEquals(1, mine.ledger.expenses.size)
    }

    @Test
    fun `writes nothing when nothing changed, and uploads again what disappeared`() = runTest {
        share(expense)
        val writes = mutableListOf<String>()
        val watched = object : RemoteFiles by remote {
            override suspend fun write(name: String, content: String, replaces: String?): String? {
                writes += name
                return remote.write(name, content, replaces)
            }
        }
        sync(mine, watched)
        assertEquals(emptyList<String>(), writes)

        File(remoteFolder, "transactions-2026-12.json").delete()
        sync(mine, watched)
        assertEquals(listOf("transactions-2026-12.json"), writes)
    }

    @Test
    fun `ignores files that do not belong to the Ledger`() = runTest {
        remote.write("access-check.txt", "not JSON", replaces = null)

        sync(mine, remote)

        assertEquals(setOf("categories.json"), mine.synced.keys)
    }

    @Test
    fun `an edit counts even if the clock is behind the version it replaces`() {
        val fromTheFuture = expense("50.00", savedAt = NOON.plusSeconds(3600))
        mine.add(fromTheFuture)

        mine.add(mine.ledger.editExpense(fromTheFuture, fromTheFuture.toDraft().copy(amount = "60"), "Anna", NOON))

        assertEquals("60.00", mine.ledger.expenses.values.single().amountPLN.toString())
    }

    private fun newPhone() = PhoneLedger(folder.newFolder())

    private fun PhoneLedger.add(expense: Expense) = add(Ledger(expenseVersions = setOf(expense)))

    private suspend fun share(expense: Expense, from: PhoneLedger = theirs, to: PhoneLedger = mine) {
        from.add(expense)
        sync(from, remote)
        sync(to, remote)
    }

    /** JUnit's assertThrows cannot call suspend functions. */
    private inline fun <reified E : Exception> assertFails(block: () -> Unit) {
        val thrown = runCatching(block).exceptionOrNull()
        assertTrue("Expected ${E::class.simpleName} but got $thrown", thrown is E)
    }

    /** Runs the test twice with new phones, which sync in one order and then in the other. */
    private fun inBothOrders(
        test: suspend (mine: PhoneLedger, theirs: PhoneLedger, syncAll: suspend () -> Unit) -> Unit,
    ) = runTest {
        for (mineFirst in listOf(true, false)) {
            remoteFolder.listFiles()!!.forEach { it.delete() }
            val mine = newPhone()
            val theirs = newPhone()
            val order = if (mineFirst) listOf(mine, theirs, mine) else listOf(theirs, mine, theirs)
            test(mine, theirs) { order.forEach { sync(it, remote) } }
        }
    }
}
