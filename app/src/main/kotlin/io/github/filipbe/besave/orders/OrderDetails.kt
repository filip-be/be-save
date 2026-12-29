package io.github.filipbe.besave.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.transactions.format
import io.github.filipbe.besave.transactions.formatPLN
import java.math.BigDecimal

/** Who got how much, with what was bought there, or which payment the money came back from. */
@Composable
fun OrderDetails(order: Order) = OrderDetails(order.sellers, order.refundOf)

@Composable
fun OrderDetails(sellers: List<Seller>, refundOf: OriginalPayment?) = Column {
    refundOf?.let { Text(stringResource(R.string.money_back_from, it.amountPLN.formatPLN(), it.date.format())) }
    for (seller in sellers) {
        WithAmount(seller.name, seller.amountPLN)
        Items(seller.items)
    }
}

@Composable
fun Items(items: List<Item>) = Column(Modifier.padding(start = 12.dp)) {
    for (item in items) WithAmount(item.describe(), item.amountPLN, isSmall = true)
}

@Composable
private fun WithAmount(text: String, amount: BigDecimal?, isSmall: Boolean = false) = Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val style = if (isSmall) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge
    Text(text, Modifier.weight(1f), style = style)
    amount?.let { Text(it.formatPLN(), style = style) }
}

/** 3 × Mydło */
fun Item.describe() = if (quantity == 1) name else "$quantity × $name"
