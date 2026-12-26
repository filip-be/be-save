package io.github.filipbe.besave.banks

import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Longer than any holidays, and than the week between two of the National Bank of Poland's weekly tables. */
private const val DAYS_BACK = 14L

/** Average rates of the National Bank of Poland. */
class NbpRates(private val url: HttpUrl, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val http = OkHttpClient()

    /**
     * The last rate published before [day], in PLN for one unit, or null if there is none.
     * Table A comes out every working day, and table B once a week for the currencies that A lacks.
     */
    suspend fun rateBefore(day: LocalDate, currency: String): BigDecimal? =
        lastRate("a", currency, day) ?: lastRate("b", currency, day)

    private suspend fun lastRate(table: String, currency: String, day: LocalDate): BigDecimal? = runInterruptible(io) {
        val url = url.newBuilder()
            .addPathSegments("api/exchangerates/rates/$table/$currency/${day.minusDays(DAYS_BACK)}/${day.minusDays(1)}/")
            .addQueryParameter("format", "json")
            .build()
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            when {
                response.code == 404 -> null
                !response.isSuccessful -> throw IOException("The National Bank of Poland answered ${response.code}")
                else -> readLastRate(response.body.string())
            }
        }
    }
}

private fun readLastRate(answer: String): BigDecimal = try {
    Json.parseToJsonElement(answer).jsonObject.getValue("rates").jsonArray.map { it.jsonObject }
        .maxBy { it.getValue("effectiveDate").jsonPrimitive.content }
        .getValue("mid").jsonPrimitive.content.toBigDecimal()
} catch (e: RuntimeException) {
    throw IOException("The answer from the National Bank of Poland makes no sense", e)
}
