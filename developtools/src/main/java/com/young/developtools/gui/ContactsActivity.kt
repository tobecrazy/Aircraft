package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.young.developtools.R
import com.young.developtools.ui.maxContentWidth
import com.young.developtools.ui.theme.AccentGreen
import com.young.developtools.ui.theme.AircraftTheme
import com.young.developtools.ui.theme.BackgroundDark
import com.young.developtools.ui.theme.HeaderBackground
import com.young.developtools.ui.theme.NeonDivider
import com.young.developtools.utils.DeveloperMode
import com.young.developtools.data.DeviceContact
import com.young.developtools.data.isValidChinaPhoneNumber
import com.young.developtools.data.isValidOptionalEmail
import com.young.developtools.viewmodel.ContactsViewModel

class ContactsActivity : BaseAircraftActivity() {
    private lateinit var viewModel: ContactsViewModel

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        if (!DeveloperMode.isEnabled(this)) {
            finish()
            return
        }
        viewModel = ViewModelProvider(this)[ContactsViewModel::class.java]
    }

    override fun initializeUI() {
        enableEdgeToEdge()
        setContent {
            AircraftTheme {
                ContactsScreen(
                    viewModel = viewModel,
                    hasReadPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED,
                    hasWritePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED,
                    onBack = { finish() }
                )
            }
        }
    }
}

@Composable
private fun ContactsScreen(
    viewModel: ContactsViewModel,
    hasReadPermission: Boolean,
    hasWritePermission: Boolean,
    onBack: () -> Unit
) {
    var readGranted by remember { mutableStateOf(hasReadPermission) }
    var writeGranted by remember { mutableStateOf(hasWritePermission) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        readGranted = result[Manifest.permission.READ_CONTACTS] == true || hasReadPermission
        writeGranted = result[Manifest.permission.WRITE_CONTACTS] == true || hasWritePermission
        viewModel.onPermissionResult(readGranted && writeGranted)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<DeviceContact?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<DeviceContact?>(null) }

    LaunchedEffect(Unit) {
        if (!readGranted || !writeGranted) {
            permissions.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
        } else {
            viewModel.onPermissionResult(true)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(BackgroundDark)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().background(HeaderBackground).statusBarsPadding().heightIn(min = 52.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.align(androidx.compose.ui.Alignment.CenterStart).size(48.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_header_back),
                    contentDescription = stringResource(FoundationR.string.contacts_back),
                    tint = AccentGreen
                )
            }
            Text(
                text = stringResource(FoundationR.string.develop_settings_assistant_module_contacts),
                modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                color = AccentGreen,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            )
        }
        NeonDivider()

        if (!readGranted || !writeGranted) {
            Surface(
                modifier = Modifier.maxContentWidth().padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        stringResource(FoundationR.string.contacts_permission_message),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = {
                        permissions.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
                    }) { Text(stringResource(FoundationR.string.contacts_grant_permission)) }
                }
            }
        } else {
            Row(
                Modifier.maxContentWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(
                    stringResource(FoundationR.string.contacts_count, state.contacts.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace
                )
                TextButton(onClick = { adding = true }, modifier = Modifier.testTag("contacts_add")) {
                    Text(stringResource(FoundationR.string.contacts_add), color = AccentGreen)
                }
            }
            if (state.error) {
                Text(
                    stringResource(FoundationR.string.contacts_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .maxContentWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            if (state.loading) Text(
                stringResource(FoundationR.string.contacts_loading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .maxContentWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
            // Adaptive grid (skill Step 4.1): one column on phones, two+ on tablets.
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 300.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.contacts, key = { it.dataId }) { contact ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                contact.name.ifBlank { stringResource(FoundationR.string.contacts_unnamed) },
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                contact.phone,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            if (contact.email.isNotBlank()) {
                                Text(
                                    stringResource(FoundationR.string.contacts_email_display, contact.email),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            if (contact.address.isNotBlank()) {
                                Text(
                                    stringResource(FoundationR.string.contacts_address_display, contact.address),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                                OutlinedButton(onClick = { editing = contact }) { Text(stringResource(FoundationR.string.contacts_edit)) }
                                OutlinedButton(onClick = { deleting = contact }) { Text(stringResource(FoundationR.string.contacts_delete)) }
                            }
                        }
                    }
                }
                if (state.contacts.isEmpty() && !state.loading && !state.error) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            stringResource(FoundationR.string.contacts_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.maxContentWidth().padding(24.dp)
                        )
                    }
                }
            }
        }
    }

    if (adding || editing != null) {
        val contact = editing
        ContactEditorDialog(
            title = stringResource(if (contact == null) FoundationR.string.contacts_add_title else FoundationR.string.contacts_edit_title),
            initialName = contact?.name.orEmpty(),
            initialPhone = contact?.phone.orEmpty(),
            initialEmail = contact?.email.orEmpty(),
            initialAddress = contact?.address.orEmpty(),
            onDismiss = { adding = false; editing = null },
            onSave = { name, phone, email, address ->
                if (contact == null) viewModel.add(name, phone, email, address)
                else viewModel.update(contact, name, phone, email, address)
                adding = false
                editing = null
            }
        )
    }
    deleting?.let { contact ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(FoundationR.string.contacts_delete_title)) },
            text = {
                Text(stringResource(
                    FoundationR.string.contacts_delete_message,
                    contact.name.ifBlank { stringResource(FoundationR.string.contacts_unnamed) }
                ))
            },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(contact.contactId); deleting = null }) {
                    Text(stringResource(FoundationR.string.contacts_delete))
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(FoundationR.string.contacts_cancel)) } }
        )
    }
}

@Composable
private fun ContactEditorDialog(
    title: String,
    initialName: String,
    initialPhone: String,
    initialEmail: String,
    initialAddress: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var name by remember(initialName, initialPhone, initialEmail, initialAddress) { mutableStateOf(initialName) }
    var phone by remember(initialName, initialPhone, initialEmail, initialAddress) { mutableStateOf(initialPhone) }
    var email by remember(initialName, initialPhone, initialEmail, initialAddress) { mutableStateOf(initialEmail) }
    var address by remember(initialName, initialPhone, initialEmail, initialAddress) { mutableStateOf(initialAddress) }
    val validPhone = isValidChinaPhoneNumber(phone)
    val invalidPhone = phone.isNotBlank() && !validPhone
    val validEmail = isValidOptionalEmail(email)
    val invalidEmail = email.isNotBlank() && !validEmail
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.imePadding().verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(FoundationR.string.contacts_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(stringResource(FoundationR.string.contacts_phone)) },
                    singleLine = true,
                    isError = invalidPhone,
                    supportingText = {
                        if (invalidPhone) Text(stringResource(FoundationR.string.contacts_phone_invalid))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(FoundationR.string.contacts_email)) },
                    singleLine = true,
                    isError = invalidEmail,
                    supportingText = {
                        if (invalidEmail) Text(stringResource(FoundationR.string.contacts_email_invalid))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(stringResource(FoundationR.string.contacts_address)) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank() && validPhone && validEmail) {
                        onSave(name.trim(), phone.trim(), email.trim(), address.trim())
                    }
                },
                enabled = name.isNotBlank() && validPhone && validEmail
            ) {
                Text(stringResource(FoundationR.string.contacts_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(FoundationR.string.contacts_cancel)) } }
    )
}
