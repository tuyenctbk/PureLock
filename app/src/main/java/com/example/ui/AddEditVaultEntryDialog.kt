package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.EncryptedVaultEntity
import com.example.service.GeneratorMode
import com.example.service.TotpAuthenticatorService

/**
 * Dialog for adding or editing an encrypted vault entry, with live otpauth:// parsing
 * and integrated Password / Diceware Passphrase / PIN Generator dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditVaultEntryDialog(
    initialItem: EncryptedVaultEntity?,
    initialShowPasswordGenerator: Boolean = false,
    initialCategory: String = "PASSWORD",
    initialTitle: String = "",
    initialSecret: String = "",
    initialUsername: String = "",
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        secret: String,
        category: String,
        username: String,
        website: String,
        notes: String,
        isPinned: Boolean,
        isFavorite: Boolean
    ) -> Unit
) {
    var title by remember(initialItem?.id, initialTitle) { mutableStateOf(initialItem?.title ?: initialTitle) }
    var secret by remember(initialItem?.id, initialSecret) { mutableStateOf(initialItem?.secretContent ?: initialSecret) }
    var category by remember(initialItem?.id, initialCategory) { mutableStateOf(initialItem?.category ?: initialCategory) }
    var username by remember(initialItem?.id, initialUsername) { mutableStateOf(initialItem?.username ?: initialUsername) }
    var website by remember(initialItem?.id) { mutableStateOf(initialItem?.websiteOrApp ?: "") }
    var notes by remember(initialItem?.id) { mutableStateOf(initialItem?.notes ?: "") }
    var isPinned by remember(initialItem?.id) { mutableStateOf(initialItem?.isPinned ?: false) }
    var isFavorite by remember(initialItem?.id) { mutableStateOf(initialItem?.isFavorite ?: false) }

    var isSecretVisible by remember { mutableStateOf(false) }
    var showPasswordGenerator by remember(initialShowPasswordGenerator) { mutableStateOf(initialShowPasswordGenerator) }
    var showQrScanner by remember { mutableStateOf(false) }

    val categories = listOf(
        Pair("PASSWORD", stringResource(R.string.category_password)),
        Pair("NOTE", stringResource(R.string.category_note)),
        Pair("CARD", stringResource(R.string.vault_filter_cards)),
        Pair("CODE_2FA", stringResource(R.string.vault_filter_2fa)),
        Pair("PIN", stringResource(R.string.category_pin))
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialItem != null) stringResource(R.string.vault_edit_title) else stringResource(R.string.vault_add_new_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Category Selector
                Text(stringResource(R.string.vault_field_category), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(categories) { (key, label) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                // Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.vault_field_title_label)) },
                    placeholder = { Text(stringResource(R.string.vault_field_title_placeholder)) },
                    modifier = Modifier.fillMaxWidth().testTag("input_vault_title"),
                    singleLine = true
                )

                // Secret / Password / 2FA Key Field
                val parsedDialogTotp = remember(category, secret) {
                    if (category == "CODE_2FA") TotpAuthenticatorService.parse(secret) else null
                }
                var uriAutoFilled by remember { mutableStateOf(false) }

                OutlinedTextField(
                    value = secret,
                    onValueChange = { updated ->
                        secret = updated
                        if (category == "CODE_2FA" && updated.trim().startsWith("otpauth://", ignoreCase = true)) {
                            val parsed = TotpAuthenticatorService.parseOtpAuthUri(updated)
                            if (parsed != null) {
                                var filled = false
                                if (title.isBlank() && parsed.issuer.isNotBlank()) {
                                    title = parsed.issuer
                                    filled = true
                                }
                                if (username.isBlank() && parsed.accountName.isNotBlank()) {
                                    username = parsed.accountName
                                    filled = true
                                }
                                if (filled) uriAutoFilled = true
                            }
                        }
                    },
                    label = {
                        Text(
                            when (category) {
                                "NOTE" -> stringResource(R.string.vault_field_note_content_label)
                                "CODE_2FA" -> stringResource(R.string.totp_field_secret_label)
                                else -> stringResource(R.string.vault_field_secret_label)
                            }
                        )
                    },
                    placeholder = if (category == "CODE_2FA") {
                        { Text(stringResource(R.string.totp_field_secret_placeholder), fontSize = 12.sp) }
                    } else null,
                    modifier = Modifier.fillMaxWidth().testTag("input_vault_secret"),
                    visualTransformation = if (isSecretVisible || category == "NOTE") {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { isSecretVisible = !isSecretVisible }) {
                            Icon(
                                imageVector = if (isSecretVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_visibility),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    maxLines = if (category == "NOTE") 5 else 1
                )

                // Full-width compact action row below secret input so password typing stays spacious
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (category == "PASSWORD" || category == "PIN") {
                        item {
                            OutlinedButton(
                                onClick = { showPasswordGenerator = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("btn_open_secret_generator")
                            ) {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (category == "PIN") R.string.gen_tab_pin else R.string.cd_generate_password
                                    ),
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = { showQrScanner = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag(if (category == "CODE_2FA") "btn_quick_scan_2fa_qr" else "btn_scan_qr_secret")
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.qr_scanner_btn_scan_or_import),
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Live 2FA TOTP Preview & otpauth:// URI auto-fill feedback
                if (category == "CODE_2FA") {
                    if (uriAutoFilled) {
                        Text(
                            text = stringResource(R.string.totp_uri_parsed_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    TotpLivePreviewStrip(
                        config = parsedDialogTotp,
                        hasInput = secret.isNotBlank()
                    )
                }

                // Modular Password / Diceware Passphrase / PIN Generator Dialog
                if (showPasswordGenerator) {
                    PasswordGeneratorDialog(
                        initialMode = if (category == "PIN") GeneratorMode.PIN else GeneratorMode.PASSWORD,
                        onUseSecret = { generated ->
                            secret = generated
                            isSecretVisible = true
                        },
                        onDismiss = { showPasswordGenerator = false }
                    )
                }

                // 2FA / Secret QR Scanner & Gallery Importer Dialog
                if (showQrScanner) {
                    TotpQrScannerDialog(
                        onDismiss = { showQrScanner = false },
                        onQrScanned = { result ->
                            showQrScanner = false
                            secret = result.suggestedSecret
                            if (title.isBlank() && result.suggestedTitle.isNotBlank()) {
                                title = result.suggestedTitle
                            }
                            if (username.isBlank() && result.suggestedAccount.isNotBlank()) {
                                username = result.suggestedAccount
                            }
                            if (result.isTotp) {
                                category = "CODE_2FA"
                            }
                            isSecretVisible = true
                        }
                    )
                }

                // Username / Account
                if (category == "PASSWORD" || category == "CODE_2FA") {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(stringResource(R.string.vault_field_username_label)) },
                        placeholder = { Text(stringResource(R.string.vault_field_username_placeholder)) },
                        modifier = Modifier.fillMaxWidth().testTag("input_vault_username"),
                        singleLine = true
                    )
                }

                // Website / App URL
                if (category == "PASSWORD") {
                    OutlinedTextField(
                        value = website,
                        onValueChange = { website = it },
                        label = { Text(stringResource(R.string.vault_field_website_label)) },
                        placeholder = { Text(stringResource(R.string.vault_field_website_placeholder)) },
                        modifier = Modifier.fillMaxWidth().testTag("input_vault_website"),
                        singleLine = true
                    )
                }

                // Additional Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.vault_field_notes_label)) },
                    modifier = Modifier.fillMaxWidth().testTag("input_vault_notes"),
                    maxLines = 3
                )

                // Pin / Favorite toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(checked = isPinned, onCheckedChange = { isPinned = it })
                        Text(stringResource(R.string.vault_field_pin_top), fontSize = 12.sp)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(checked = isFavorite, onCheckedChange = { isFavorite = it })
                        Text(stringResource(R.string.vault_field_favorite), fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() && secret.isNotBlank()) {
                        onSave(title.trim(), secret.trim(), category, username.trim(), website.trim(), notes.trim(), isPinned, isFavorite)
                    }
                },
                enabled = title.isNotBlank() && secret.isNotBlank(),
                modifier = Modifier.testTag("btn_save_vault_item")
            ) {
                Text(stringResource(R.string.vault_btn_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
