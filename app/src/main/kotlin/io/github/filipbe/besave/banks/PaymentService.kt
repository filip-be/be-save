package io.github.filipbe.besave.banks

/** Przelewy24 belongs to PayPro, and either name can be on a payment. */
private val PAYMENT_SERVICES = listOf("Allegro", "Autopay", "PayPro", "PayU", "Przelewy24", "Tpay")

/** Whether each payment to [name] can be for something else. */
fun isPaymentService(name: String) = PAYMENT_SERVICES.any { name.contains(it, ignoreCase = true) }
