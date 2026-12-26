package io.github.filipbe.besave.banks.bankaccounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.Bank
import java.io.IOException

/** There are hundreds of small banks in Poland, so the User types a part of the name. */
@Composable
fun PickBankScreen(findBanks: suspend () -> List<Bank>, onPick: (Bank) -> Unit) {
    var banks by remember { mutableStateOf<List<Bank>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(1) }
    var typed by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(attempt) {
        problem = null
        try {
            banks = findBanks()
        } catch (e: IOException) {
            problem = e.message.orEmpty()
        }
    }

    Column(Modifier.fillMaxSize()) {
        problem?.let {
            Text(stringResource(R.string.banks_not_found, it), Modifier.padding(16.dp))
            Button({ attempt++ }, Modifier.padding(16.dp)) { Text(stringResource(R.string.try_again)) }
            return@Column
        }
        val found = banks
        if (found == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Column
        }
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            label = { Text(stringResource(R.string.bank)) },
            singleLine = true,
        )
        LazyColumn {
            items(found.filter { it.name.contains(typed.trim(), ignoreCase = true) }) { bank ->
                ListItem(Modifier.clickable { onPick(bank) }) { Text(bank.name) }
            }
        }
    }
}
