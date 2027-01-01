package io.github.filipbe.besave.banks

/** What can be in the name on a payment, and the Payment Service that it means. The marketplaces come first, because they say more. */
val PAYMENT_SERVICES = mapOf(
    "AliExpress" to "AliExpress",
    "Allegro" to "Allegro",
    "Amazon" to "Amazon",
    "AMZN" to "Amazon",
    "OLX" to "OLX",
    "Temu" to "Temu",
    "Vinted" to "Vinted",
    "Autopay" to "Autopay",
    "PayPro" to "Przelewy24",
    "PayU" to "PayU",
    "Przelewy24" to "Przelewy24",
    "Tpay" to "Tpay",
)

/** The Payment Service that [name] means, also if it is only a part of it. */
fun paymentServiceIn(name: String): String? =
    PAYMENT_SERVICES.entries.find { (part) -> name.contains(part, ignoreCase = true) }?.value
