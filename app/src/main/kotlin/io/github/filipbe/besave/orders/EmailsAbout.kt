package io.github.filipbe.besave.orders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.transactions.format
import java.io.IOException
import kotlinx.coroutines.flow.Flow

/**
 * The emails in this phone's mailbox that may be about [bankTransaction], without the [used] ones that belong to a payment
 * already. Nothing of them becomes part of the Ledger unless the User picks one, or keeps the [productsIn] one of a shop.
 */
@Composable
fun EmailsAbout(
    bankTransaction: BankTransaction,
    used: Set<String>,
    read: (BankTransaction) -> Flow<FoundEmail>,
    productsIn: (FoundEmail.OfShop) -> List<Item>,
    onPick: (FoundEmail.OfPayment) -> Unit,
    onKeep: (FoundEmail.OfShop, List<Item>) -> Unit,
) {
    var emails by remember { mutableStateOf(emptyList<FoundEmail>()) }
    var problem by remember { mutableStateOf<IOException?>(null) }
    var opened by remember { mutableStateOf<FoundEmail.OfShop?>(null) }
    LaunchedEffect(bankTransaction.version) {
        try {
            read(bankTransaction).collect { emails += it }
        } catch (e: IOException) {
            problem = e
        }
    }

    for (email in emails) {
        when (email) {
            is FoundEmail.OfPayment -> Column(Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.is_it_this_order, email.service, email.arrivedOn.format()))
                OrderDetails(email.order.sellers, email.order.refundOf)
                Button({ onPick(email) }) { Text(stringResource(R.string.yes_this_order)) }
            }

            is FoundEmail.OfShop -> if (email.source !in used) {
                Column(Modifier.fillMaxWidth().clickable { opened = email }.padding(vertical = 8.dp)) {
                    Text(stringResource(R.string.email_from, email.from), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(email.subject, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
                val products = productsIn(email)
                if (products.isNotEmpty()) {
                    Items(products)
                    Button({ onKeep(email, products) }) { Text(stringResource(R.string.keep_products)) }
                }
            }
        }
    }
    problem?.let { Text(stringResource(R.string.emails_not_read, describeGmail(it)), color = MaterialTheme.colorScheme.error) }
    opened?.let { OpenedEmail(it) { opened = null } }
}

/** Only text, so that nothing in it can be loaded or tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpenedEmail(email: FoundEmail.OfShop, onClose: () -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose,
    sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
) {
    val lines = remember(email) { email.text.lines() }
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        item {
            Text(email.subject, style = MaterialTheme.typography.titleMedium)
            Text("${email.from} · ${email.arrivedOn.format()}", style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.email_only_here), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
            Items(email.items)
        }
        items(lines) { Text(it) }
    }
}
