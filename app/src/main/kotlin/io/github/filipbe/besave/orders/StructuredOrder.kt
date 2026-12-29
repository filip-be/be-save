package io.github.filipbe.besave.orders

import io.github.filipbe.besave.merchants.nameId
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** More than any basket has. */
private const val MOST_ORDERS = 100
private const val MOST_ITEMS = 500

private val PRICE = Regex("""\d{1,9}(\.\d{1,2}0*)?""")
private val QUANTITY = Regex("""\d{1,5}(\.0+)?""")

/**
 * Allegro's email about one payment. The structured data has each seller with the products and the price together with
 * the delivery. What was really paid, such as after a coupon, is only in the text.
 */
fun readAllegro(email: Email): PaymentEmail? {
    val sellers = structuredSellersIn(email) ?: return null
    val paid = waysToRead(email).firstNotNullOfOrNull(::paidIn) ?: sellers.sumOf { it.amountPLN }
    return PaymentEmail(paid, spread(paid, sellers))
}

/** "Płatność", and the amount below it. */
private fun paidIn(lines: List<String>): BigDecimal? =
    lines.zipWithNext().filter { (label) -> label == "Płatność" }.mapNotNull { (_, amount) -> amountIn(amount) }.distinct().singleOrNull()

/**
 * Lets the [sellers] together get what was [paid]. A difference is spread in proportion, and the last grosz goes to
 * the one who gets the most. Those who are left with nothing go away.
 */
fun spread(paid: BigDecimal, sellers: List<Seller>): List<Seller> {
    val total = sellers.sumOf { it.amountPLN }
    if (total.signum() == 0) return emptyList()
    val amounts = sellers.map { (it.amountPLN * paid).divide(total, 2, RoundingMode.HALF_UP) }
    val largest = sellers.indices.maxBy { sellers[it].amountPLN }
    val rest = paid - amounts.sumOf { it }
    return sellers.mapIndexed { index, seller -> seller.copy(amountPLN = if (index == largest) amounts[index] + rest else amounts[index]) }
        .filter { it.amountPLN.signum() > 0 }
}

/** The sellers in the schema.org Orders of an email, each once. Null if there are none, or if BeSave does not understand one of them. */
fun structuredSellersIn(email: Email): List<Seller>? {
    val orders = structuredDataIn(email.html.orEmpty()).flatMap(::ordersIn)
    if (orders.isEmpty() || orders.size > MOST_ORDERS) return null
    return orders.map { sellerIn(it) ?: return null }
        .groupBy { nameId(it.name) }.values
        .map { same -> Seller(same.first().name, same.sumOf { it.amountPLN }, same.flatMap { it.items }) }
}

private fun ordersIn(json: String): List<JsonObject> {
    if (isNestedTooDeeply(json)) return emptyList()
    val content = try {
        Json.parseToJsonElement(json)
    } catch (_: IllegalArgumentException) {
        return emptyList()
    }
    return listOf(content).flatMap { it.each() }.flatMap { listOf(it) + it["@graph"].each() }.filter { it.text("@type") == "Order" }
}

private fun sellerIn(order: JsonObject): Seller? {
    val name = (order["seller"] as? JsonObject)?.text("name")?.let { withoutContacts(nameFrom(it)) }.orEmpty()
    val price = order.price()
    val items = order["acceptedOffer"].each().map { itemIn(it) ?: return null }
    return if (name.isEmpty() || price == null || items.isEmpty() || items.size > MOST_ITEMS) null else Seller(name, price, items)
}

private fun itemIn(offer: JsonObject): Item? {
    val name = (offer["itemOffered"] as? JsonObject)?.text("name")?.let(::nameFrom).orEmpty()
    val quantity = ((offer["eligibleQuantity"] as? JsonObject)?.text("value") ?: "1").takeIf(QUANTITY::matches)?.substringBefore('.')?.toInt()
    val price = offer.price()
    return if (name.isEmpty() || price == null || quantity == null) null else Item(name, quantity, price * quantity.toBigDecimal())
}

private fun JsonObject.price(): BigDecimal? =
    text("price")?.takeIf { text("priceCurrency") == "PLN" && PRICE.matches(it) }?.toBigDecimal()?.setScale(2, RoundingMode.HALF_UP)

private fun JsonObject.text(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull

/** Where there can be several, a single one may stand alone. */
private fun JsonElement?.each(): List<JsonObject> = when (this) {
    is JsonArray -> filterIsInstance<JsonObject>()
    is JsonObject -> listOf(this)
    else -> emptyList()
}
