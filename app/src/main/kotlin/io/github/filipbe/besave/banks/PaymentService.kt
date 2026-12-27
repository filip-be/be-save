package io.github.filipbe.besave.banks

/** Przelewy24 belongs to PayPro and AMZN is Amazon, and either name can be on a payment. */
private val PAYMENT_SERVICES = listOf(
    "AliExpress", "Allegro", "Amazon", "AMZN", "OLX", "Temu", "Vinted", // Marketplaces
    "Autopay", "PayPro", "PayU", "Przelewy24", "Tpay",
)

/** Whether each payment to [name] can be for something else. */
fun isPaymentService(name: String) = PAYMENT_SERVICES.any { name.contains(it, ignoreCase = true) }
