package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EncryptedVaultEntity
import com.example.util.ClipboardSecurityManager
import com.example.util.DonationChannelsHelper
import com.example.service.TotpAuthenticatorService
import com.example.service.TotpConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun TotpQrExportDialog(
    item: EncryptedVaultEntity,
    totpConfig: TotpConfig,
    autoClearDurationSec: Int = 30,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val otpAuthUri = remember(item.id, totpConfig, item.title, item.username) {
        TotpAuthenticatorService.buildOtpAuthUri(
            config = totpConfig,
            fallbackIssuer = item.title,
            fallbackAccount = item.username
        )
    }

    val qrBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = otpAuthUri) {
        value = withContext(Dispatchers.IO) {
            DonationChannelsHelper.generateQrCodeBitmap(otpAuthUri, sizePx = 560)?.asImageBitmap()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.QrCode2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.totp_qr_dialog_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    if (item.username.isNotBlank()) {
                        Text(
                            text = item.username,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.totp_qr_meta_format,
                            totpConfig.digits,
                            totpConfig.periodSeconds,
                            totpConfig.algorithm.label
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Crisp white quiet-zone QR code card for reliable scanning on another device
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier.size(216.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = qrBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = stringResource(R.string.totp_qr_cd, item.title),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("img_totp_qr_code")
                            )
                        } else {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.totp_qr_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                FilledTonalButton(
                    onClick = {
                        ClipboardSecurityManager.copySensitive(
                            context = context,
                            label = item.title,
                            sensitiveText = otpAuthUri,
                            autoClearDurationSec = autoClearDurationSec
                        )
                        Toast.makeText(
                            context,
                            context.getString(R.string.totp_qr_uri_copied),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_copy_totp_uri")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.totp_qr_copy_uri_btn))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_close_totp_qr")
            ) {
                Text(stringResource(R.string.totp_qr_close_btn))
            }
        }
    )
}
