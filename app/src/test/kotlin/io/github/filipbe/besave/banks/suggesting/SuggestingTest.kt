package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.FakeGmail
import io.github.filipbe.besave.FakeModel
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.categories.CategoryDraft
import io.github.filipbe.besave.categories.addCategory
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.orders.OrderSearch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield

/** Asking the model in the background. */
class SuggestingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val phoneFolder by lazy { folder.newFolder() }
    private val phone by lazy { PhoneLedger(phoneFolder) }
    private val modelFile by lazy { ModelFile(File(phoneFolder, "model"), BASAL_MINI) { null } }
    private val model = FakeModel().apply { knows("a" to "Hobby") }
    private val gmail = FakeGmail()
    private val products by lazy { ShopProducts(phoneFolder, phone, OrderSearch(phoneFolder, phone, gmail.on(phoneFolder)), model) }
    private val file by lazy { File(phoneFolder, "suggestions.json") }

    @After
    fun stop() = gmail.close()

    @Test
    fun `asks once about each Merchant, those with the most payments first, and frees the model`() = runTest {
        haveModel()
        import("Alfa", "Barka", "Barka", "Cukiernia", "Cukiernia", "Cukiernia")
        val suggesting = start()
        val before = phone.ledger
        suggesting.run()

        assertEquals(List(3) { "cukiernia" } + List(3) { "barka" } + List(3) { "alfa" }, model.asked.map { it.first.substringAfterLast(' ') })
        assertEquals(listOf("Cukiernia", "Barka", "Alfa"), suggesting.suggestions())
        assertFalse(model.isLoaded)
        assertEquals("It is not part of the Ledger", before, phone.ledger)

        // Another payment to one of them is no new question, also after the app was closed.
        import("Alfa")
        start().run()
        assertEquals(9, model.asked.size)
        assertFalse("alfa" in file.readText().lowercase())
    }

    @Test
    fun `does nothing without the model`() = runTest {
        import("Alfa")
        val suggesting = start()
        suggesting.run()
        assertTrue(model.asked.isEmpty() && suggesting.suggestions().isEmpty())

        haveModel()
        model.failure = IOException("Not a model")
        suggesting.run()
        assertTrue(suggesting.suggestions().isEmpty())

        model.failure = null
        suggesting.run()
        assertEquals(listOf("Alfa"), suggesting.suggestions())
    }

    @Test
    fun `asks again once the Categories have changed, and forgets what it need not know any more`() = runTest {
        haveModel()
        import("Alfa", "Barka")
        val suggesting = start()
        suggesting.run()
        val before = suggesting.answers
        phone.change { it.retireCategory(it.categories.getValue("leki"), "Anna", NOON) }
        assertTrue(suggesting.suggestions().isEmpty())

        suggesting.run()
        assertEquals("Only about the Categories", 6 + 2, model.asked.size)
        assertTrue(before.categories.keys.none { it in suggesting.answers.categories })

        decide("Alfa")
        suggesting.run()
        assertEquals(listOf(2, 1), suggesting.answers.run { listOf(yes.size, categories.size) })
    }

    @Test
    fun `goes on where a stopped run was`() = runBlocking {
        haveModel()
        import("Alfa", "Barka")
        val stopped = CompletableDeferred<Unit>()
        val slow = object : DecisionModel by model {
            override suspend fun probabilities(state: String, question: String, options: List<String>): List<Double> {
                yield() // Where a cancelled run ends.
                return model.probabilities(state, question, options).also { if (model.asked.size == 4) stopped.complete(Unit) }
            }
        }
        val run = launch { Suggesting(phoneFolder, phone, modelFile, slow, products).run() }
        stopped.await()
        run.cancelAndJoin()
        assertFalse(model.isLoaded)

        val again = start()
        again.run()
        assertEquals(2, again.suggestions().size)
        assertTrue("${model.asked.size}", model.asked.size in 6..7)
    }

    /** The User decides, imports more or deletes the model while it works. */
    @Test
    fun `looks at what waits before each question`() = runTest {
        haveModel()
        import("Alfa", "Alfa", "Barka")
        val knows = model.likely
        model.likely = { state, options ->
            when (model.asked.size) {
                1 -> decide("Barka")
                2 -> import("Cukiernia")
                5 -> modelFile.delete()
            }
            knows(state, options)
        }
        val suggesting = start()
        suggesting.run()

        assertEquals(5, model.asked.size)
        assertTrue(model.asked.none { "barka" in it.first })
        assertEquals(listOf("Alfa"), suggesting.suggestions())
        assertFalse(model.isLoaded)
    }

    @Test
    fun `leaves out what is too long for the model, and does not ask again`() = runTest {
        haveModel()
        import("Alfa", "Barka")
        val knows = model.likely
        model.likely = { state, options ->
            require("alfa" !in state)
            knows(state, options)
        }
        val suggesting = start()
        suggesting.run()
        assertEquals(listOf("Barka"), suggesting.suggestions())

        val asked = model.asked.size
        suggesting.run()
        assertEquals(asked, model.asked.size)
    }

    @Test
    fun `goes on without a Category if there are more than the model takes`() = runTest {
        haveModel()
        import("Alfa", "Barka")
        model.knows("alfa" to "Hobby", own = setOf("barka"))
        val group = phone.ledger.groups.getValue("dom")
        phone.change { List(CODES.size) { own -> addCategory(CategoryDraft("Kot $own", group), "Anna", NOON) }.reduce(Ledger::plus) }

        val suggesting = start()
        suggesting.run()
        assertEquals(listOf("Barka"), suggesting.suggestions())
    }

    @Test
    fun `starts over with a file that it cannot read, and deletes it when signing out`() = runTest {
        haveModel()
        import("Alfa")
        for (broken in listOf("", "{\"yes\":", "[]", "{\"yes\":{\"a\":null}}")) {
            file.writeText(broken)
            val suggesting = start()
            assertEquals(Answers(), suggesting.answers)
            suggesting.run()
            assertEquals(listOf("Alfa"), suggesting.suggestions())
        }
        val suggesting = start()
        assertEquals(listOf("Alfa"), suggesting.suggestions())
        suggesting.clear()
        assertFalse(file.exists())
        assertEquals(Answers(), suggesting.answers)
    }

    /** As if the app had just started. */
    private fun start() = Suggesting(phoneFolder, phone, modelFile, model, products).also { it.open() }

    private fun haveModel() {
        modelFile.file.parentFile!!.mkdirs()
        modelFile.file.writeText("A stand-in")
        modelFile.open()
    }

    private fun import(vararg names: String) = phone.add(ledgerWith(names.map { bankTransaction("10.00", it) }))

    private fun decide(name: String) = phone.change { ledger -> ledger.decide(ledger.toReview.values.first { it.name == name }, expense("10.00"), NOON) }

    private fun Suggesting.suggestions() = phone.ledger.findSuggestions(answers).values.map { it.waiting.name }
}
