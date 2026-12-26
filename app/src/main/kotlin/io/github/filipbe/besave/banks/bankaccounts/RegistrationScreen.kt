package io.github.filipbe.besave.banks.bankaccounts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BANK_REDIRECT
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CONTROL_PANEL = "https://enablebanking.com/cp/applications"

/** Leads the User through registering with Enable Banking, which is needed once per phone, or corrects the id they [registered]. */
@Composable
fun RegistrationScreen(registered: String?, certificate: () -> String, onRegister: (applicationId: String) -> Unit) {
    var applicationId by rememberSaveable { mutableStateOf(registered.orEmpty()) }
    val browser = LocalUriHandler.current

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.register_why))

        Text(stringResource(R.string.register_certificate))
        SaveCertificate(certificate)

        Text(stringResource(R.string.register_application))
        SelectionContainer { Text(BANK_REDIRECT, style = MaterialTheme.typography.titleMedium) }
        OutlinedButton({ browser.openUri(CONTROL_PANEL) }) { Text(stringResource(R.string.open_enable_banking)) }

        Text(stringResource(R.string.register_accounts))

        Text(stringResource(R.string.register_id))
        OutlinedTextField(
            value = applicationId,
            onValueChange = { applicationId = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.application_id)) },
            singleLine = true,
        )
        Button({ onRegister(applicationId) }, Modifier.fillMaxWidth(), enabled = applicationId.isNotBlank()) {
            Text(stringResource(R.string.save))
        }
    }
}

/** Saves a file, because Enable Banking's page asks for one. The first time, the phone needs a while to create its key. */
@Composable
private fun SaveCertificate(certificate: () -> String) {
    val files = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    val save = rememberLauncherForActivityResult(CreateDocument("application/x-pem-file")) { file ->
        if (file == null) return@rememberLauncherForActivityResult
        scope.launch {
            working = true
            problem = try {
                withContext(Dispatchers.IO) { files.openOutputStream(file)!!.use { it.write(certificate().toByteArray()) } }
                null
            } catch (e: IOException) {
                e.message.orEmpty()
            }
            working = false
        }
    }
    OutlinedButton({ save.launch("besave.pem") }, enabled = !working) { Text(stringResource(R.string.save_certificate)) }
    problem?.let { Text(stringResource(R.string.certificate_failed, it), color = MaterialTheme.colorScheme.error) }
}
