package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyOff
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.service.BackupVerificationResult
import com.example.service.BackupVerificationStatus
import com.example.util.LocaleDateFormatter

@Composable
fun BackupVerifierDialog(
    passphrase: String,
    isBusy: Boolean,
    result: BackupVerificationResult?,
    onPassphraseChange: (String) -> Unit,
    onVerify: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.backup_verify_dialog_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.backup_verify_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = passphrase,
                    onValueChange = onPassphraseChange,
                    label = { Text(stringResource(R.string.import_passphrase_label)) },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_verify_backup_passphrase")
                )

                if (isBusy) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.backup_verify_checking),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                if (result != null && !isBusy) {
                    val isValid = result.status == BackupVerificationStatus.VALID
                    val containerColor = if (isValid) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
                    }
                    val contentColor = if (isValid) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                    val icon = when (result.status) {
                        BackupVerificationStatus.VALID -> Icons.Default.CheckCircle
                        BackupVerificationStatus.WRONG_PASSPHRASE -> Icons.Default.KeyOff
                        BackupVerificationStatus.CORRUPTED -> Icons.Default.ErrorOutline
                    }
                    val headline = when (result.status) {
                        BackupVerificationStatus.VALID -> stringResource(R.string.backup_verify_status_valid)
                        BackupVerificationStatus.WRONG_PASSPHRASE -> stringResource(R.string.backup_verify_status_wrong_pass)
                        BackupVerificationStatus.CORRUPTED -> stringResource(R.string.backup_verify_status_corrupted)
                    }

                    Surface(
                        color = containerColor,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_backup_verify_result")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
                                Text(
                                    text = headline,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = contentColor
                                )
                            }

                            if (isValid) {
                                if (result.archiveTimestampMs > 0L) {
                                    Text(
                                        text = stringResource(
                                            R.string.backup_verify_meta_date,
                                            remember(result.archiveTimestampMs) {
                                                LocaleDateFormatter.formatMediumDateTime(result.archiveTimestampMs)
                                            },
                                            result.appVersion.ifBlank { "—" }
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = contentColor
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.backup_verify_counts_vault,
                                        result.activeVaultItemsCount,
                                        result.trashedVaultItemsCount,
                                        result.passwordHistoryEntriesCount
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = contentColor
                                )
                                Text(
                                    text = stringResource(
                                        R.string.backup_verify_counts_other,
                                        result.lockedAppsCount,
                                        result.scheduleRulesCount,
                                        result.privatePhotosCount
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = contentColor
                                )
                                Text(
                                    text = stringResource(
                                        R.string.backup_verify_crypto_meta,
                                        result.algorithm,
                                        result.kdfIterations
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onVerify,
                enabled = !isBusy && passphrase.isNotBlank(),
                modifier = Modifier.testTag("btn_run_backup_verify")
            ) {
                Text(stringResource(R.string.backup_verify_action_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.totp_qr_close_btn))
            }
        }
    )
}
