package io.github.filipbe.besave.banks.bankaccounts

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BANK_REDIRECT
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CONTROL_PANEL = "https://enablebanking.com/cp/applications"

/** The fields of Enable Banking's form, which is only in English, with what to enter in each. */
private val FORM = listOf(
    "Allowed redirect URLs (one per line)" to BANK_REDIRECT,
    "Application name" to "BeSave",
    "Application description" to "BeSave",
    "Privacy URL of the application" to "https://filip-be.github.io/be-save/privacy.html",
    "Terms URL of the application" to "https://filip-be.github.io/be-save/terms.html",
)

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
        Certificate(certificate)

        Text(stringResource(R.string.register_application))
        OutlinedButton({ browser.openUri(CONTROL_PANEL) }) { Text(stringResource(R.string.open_enable_banking)) }
        Text(stringResource(R.string.register_details))
        for ((field, content) in FORM) FieldToCopy(field, content)
        Text(stringResource(R.string.register_submit))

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

@Composable
private fun FieldToCopy(field: String, content: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Column(Modifier.weight(1f)) {
        Text(field, style = MaterialTheme.typography.bodySmall)
        Text(content, style = MaterialTheme.typography.titleMedium)
    }
    IconButton({ scope.launch { clipboard.setText(content) } }) {
        Icon(painterResource(R.drawable.copy), stringResource(R.string.copy_field, field))
    }
}

private suspend fun Clipboard.setText(text: String) = setClipEntry(ClipData.newPlainText("BeSave", text).toClipEntry())

/** Enable Banking's page wants it pasted. A file helps to bring it to a computer. */
@Composable
private fun Certificate(certificate: () -> String) {
    val files = LocalContext.current.contentResolver
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    /** The first time, the phone needs a while to create its key. */
    fun handOver(receive: suspend (String) -> Unit) {
        scope.launch {
            working = true
            problem = try {
                receive(withContext(Dispatchers.IO) { certificate() })
                null
            } catch (e: IOException) {
                e.message.orEmpty()
            }
            working = false
        }
    }
    val save = rememberLauncherForActivityResult(CreateDocument("application/x-pem-file")) { file ->
        if (file == null) return@rememberLauncherForActivityResult
        handOver { content ->
            withContext(Dispatchers.IO) { files.openOutputStream(file)!!.use { it.write(content.toByteArray()) } }
        }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { handOver { clipboard.setText(it) } },
            enabled = !working,
        ) { Text(stringResource(R.string.copy_certificate)) }
        OutlinedButton({ save.launch("besave.pem") }, enabled = !working) { Text(stringResource(R.string.save_certificate)) }
    }
    problem?.let { Text(stringResource(R.string.certificate_failed, it), color = MaterialTheme.colorScheme.error) }
}
