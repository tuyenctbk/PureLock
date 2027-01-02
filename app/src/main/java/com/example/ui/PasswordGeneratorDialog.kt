package com.example.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.service.*
import com.example.ui.theme.StatusStrongGreen
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.util.ClipboardSecurityManager
import kotlin.math.roundToInt

/**
 * Modular Password, Diceware Passphrase & PIN Generator Dialog with live entropy meter
 * and ephemeral memory-only session history (last 10 generated secrets).
 */
@Composable
fun PasswordGeneratorDialog(
    initialMode: GeneratorMode = GeneratorMode.PASSWORD,
    autoClearDurationSec: Int = 30,
    onUseSecret: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val service = remember { PasswordGeneratorService() }

    var activeMode by remember { mutableStateOf(initialMode) }

    // Password Config State
    var pwLength by remember { mutableIntStateOf(20) }
    var pwUpper by remember { mutableStateOf(true) }
    var pwLower by remember { mutableStateOf(true) }
    var pwNumbers by remember { mutableStateOf(true) }
    var pwSymbols by remember { mutableStateOf(true) }
    var pwNoAmbiguous by remember { mutableStateOf(false) }

    // Passphrase Config State
    var wordCount by remember { mutableIntStateOf(5) }
    var separator by remember { mutableStateOf("-") }
    var capitalizeWords by remember { mutableStateOf(true) }
    var appendNumber by remember { mutableStateOf(true) }

    // PIN Config State
    var pinLength by remember { mutableIntStateOf(6) }
    var avoidSimplePin by remember { mutableStateOf(true) }

    // Generated Secret & Ephemeral History
    var currentSecret by remember { mutableStateOf("") }
    var currentEntropy by remember { mutableDoubleStateOf(0.0) }
    var regenerateCount by remember { mutableIntStateOf(0) }
    var history by remember { mutableStateOf(PasswordGeneratorService.sessionHistory.snapshot()) }

    fun regenerateAndRecord(mode: GeneratorMode = activeMode) {
        val (value, entropy) = when (mode) {
            GeneratorMode.PASSWORD -> {
                val cfg = PasswordGeneratorConfig(
                    length = pwLength,
                    includeUppercase = pwUpper,
                    includeLowercase = pwLower,
                    includeNumbers = pwNumbers,
                    includeSymbols = pwSymbols,
                    excludeAmbiguous = pwNoAmbiguous
                )
                val v = service.generatePassword(cfg)
                v to service.calculateEntropyBits(v)
            }
            GeneratorMode.PASSPHRASE -> {
                val cfg = PassphraseConfig(
                    wordCount = wordCount,
                    separator = separator,
                    capitalizeWords = capitalizeWords,
                    appendNumber = appendNumber
                )
                val v = service.generatePassphrase(cfg)
                v to service.calculatePassphraseEntropyBits(cfg)
            }
            GeneratorMode.PIN -> {
                val cfg = PinGeneratorConfig(
                    length = pinLength,
                    avoidSimplePatterns = avoidSimplePin
                )
                val v = service.generateConfiguredPin(cfg)
                v to service.calculatePinEntropyBits(cfg)
            }
        }
        currentSecret = value
        currentEntropy = entropy
        PasswordGeneratorService.sessionHistory.record(
            GeneratedSecretEntry(value = value, mode = mode, entropyBits = entropy)
        )
        history = PasswordGeneratorService.sessionHistory.snapshot()
    }

    LaunchedEffect(
        activeMode,
        pwLength, pwUpper, pwLower, pwNumbers, pwSymbols, pwNoAmbiguous,
        wordCount, separator, capitalizeWords, appendNumber,
        pinLength, avoidSimplePin
    ) {
        regenerateAndRecord(activeMode)
    }

    val strength = remember(currentEntropy) { service.calculateStrengthForEntropy(currentEntropy) }
    val targetStrengthColor = when (strength) {
        PasswordStrength.VERY_STRONG -> StatusSuccess
        PasswordStrength.STRONG -> StatusStrongGreen
        PasswordStrength.MEDIUM -> StatusWarning
        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
    }
    val strengthColor by animateColorAsState(
        targetValue = targetStrengthColor,
        animationSpec = tween(durationMillis = 260),
        label = "GeneratorStrengthColor"
    )
    val animatedEntropyProgress by animateFloatAsState(
        targetValue = (currentEntropy / 100.0).toFloat().coerceIn(0.08f, 1f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "GeneratorEntropyProgress"
    )
    val refreshRotation by animateFloatAsState(
        targetValue = regenerateCount * 360f,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "GeneratorRefreshRotation"
    )
    val strengthLabel = stringResource(
        when (strength) {
            PasswordStrength.VERY_STRONG -> R.string.insights_strength_very_strong
            PasswordStrength.STRONG -> R.string.insights_strength_strong
            PasswordStrength.MEDIUM -> R.string.insights_strength_fair
            PasswordStrength.WEAK -> R.string.insights_strength_weak
        }
    )

    val copiedToast = stringResource(R.string.gen_copied_toast)
    val secretClipboardLabel = stringResource(R.string.clipboard_secret_label)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("dialog_password_generator")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.gen_dialog_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.btn_close))
                    }
                }

                // 3-Mode Tab Bar
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(
                        GeneratorMode.PASSWORD to R.string.gen_tab_password,
                        GeneratorMode.PASSPHRASE to R.string.gen_tab_passphrase,
                        GeneratorMode.PIN to R.string.gen_tab_pin
                    )
                    modes.forEachIndexed { idx, (mode, labelRes) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                            selected = activeMode == mode,
                            onClick = { activeMode = mode },
                            modifier = Modifier.testTag("tab_gen_${mode.name.lowercase()}")
                        ) {
                            Text(stringResource(labelRes), fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }

                // Generated Secret Preview Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, strengthColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnimatedContent(
                            targetState = currentSecret,
                            transitionSpec = {
                                (fadeIn(tween(180)) + slideInVertically { it / 5 }) togetherWith
                                    (fadeOut(tween(120)) + slideOutVertically { -it / 5 })
                            },
                            label = "GeneratedSecretTransition"
                        ) { secretValue ->
                            Text(
                                text = secretValue,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (activeMode == GeneratorMode.PASSPHRASE) 15.sp else 18.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("txt_generated_secret")
                            )
                        }

                        LinearProgressIndicator(
                            progress = { animatedEntropyProgress },
                            color = strengthColor,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strengthLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = strengthColor
                            )
                            Text(
                                text = stringResource(R.string.gen_entropy_format, currentEntropy),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    regenerateCount++
                                    regenerateAndRecord(activeMode)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_gen_regenerate")
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer { rotationZ = refreshRotation }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.gen_btn_regenerate), fontSize = 12.sp)
                            }
                            FilledTonalButton(
                                onClick = {
                                    ClipboardSecurityManager.copySensitive(
                                        context = context,
                                        label = secretClipboardLabel,
                                        sensitiveText = currentSecret,
                                        autoClearDurationSec = autoClearDurationSec
                                    )
                                    Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_gen_copy")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.gen_btn_copy), fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Mode-Specific Controls
                when (activeMode) {
                    GeneratorMode.PASSWORD -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.gen_length_format, pwLength),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = pwLength.toFloat(),
                                onValueChange = { pwLength = it.roundToInt() },
                                valueRange = 8f..40f,
                                steps = 31
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = pwUpper,
                                    onClick = { if (pwUpper && !pwLower && !pwNumbers && !pwSymbols) return@FilterChip; pwUpper = !pwUpper },
                                    label = { Text(stringResource(R.string.gen_opt_uppercase), fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = pwLower,
                                    onClick = { if (pwLower && !pwUpper && !pwNumbers && !pwSymbols) return@FilterChip; pwLower = !pwLower },
                                    label = { Text(stringResource(R.string.gen_opt_lowercase), fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = pwNumbers,
                                    onClick = { if (pwNumbers && !pwUpper && !pwLower && !pwSymbols) return@FilterChip; pwNumbers = !pwNumbers },
                                    label = { Text(stringResource(R.string.gen_opt_numbers), fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = pwSymbols,
                                    onClick = { if (pwSymbols && !pwUpper && !pwLower && !pwNumbers) return@FilterChip; pwSymbols = !pwSymbols },
                                    label = { Text(stringResource(R.string.gen_opt_symbols), fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            FilterChip(
                                selected = pwNoAmbiguous,
                                onClick = { pwNoAmbiguous = !pwNoAmbiguous },
                                label = { Text(stringResource(R.string.gen_opt_no_ambiguous), fontSize = 11.sp) },
                                leadingIcon = {
                                    if (pwNoAmbiguous) Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }

                    GeneratorMode.PASSPHRASE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.gen_words_format, wordCount),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = wordCount.toFloat(),
                                onValueChange = { wordCount = it.roundToInt() },
                                valueRange = 3f..8f,
                                steps = 4
                            )
                            Text(
                                text = stringResource(R.string.gen_opt_separator),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "-" to R.string.gen_sep_hyphen,
                                    "_" to R.string.gen_sep_underscore,
                                    "." to R.string.gen_sep_dot,
                                    " " to R.string.gen_sep_space
                                ).forEach { (sep, labelRes) ->
                                    FilterChip(
                                        selected = separator == sep,
                                        onClick = { separator = sep },
                                        label = { Text(stringResource(labelRes), fontSize = 11.sp, maxLines = 1) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = capitalizeWords,
                                    onClick = { capitalizeWords = !capitalizeWords },
                                    label = { Text(stringResource(R.string.gen_opt_capitalize), fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = appendNumber,
                                    onClick = { appendNumber = !appendNumber },
                                    label = { Text(stringResource(R.string.gen_opt_append_number), fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    GeneratorMode.PIN -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.gen_length_format, pinLength),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = pinLength.toFloat(),
                                onValueChange = { pinLength = it.roundToInt() },
                                valueRange = 4f..12f,
                                steps = 7
                            )
                            FilterChip(
                                selected = avoidSimplePin,
                                onClick = { avoidSimplePin = !avoidSimplePin },
                                label = { Text(stringResource(R.string.gen_opt_avoid_simple), fontSize = 11.sp) },
                                leadingIcon = {
                                    if (avoidSimplePin) Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }

                // Ephemeral Memory-Only Session History
                if (history.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.gen_history_title, history.size),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.gen_history_ephemeral_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                        TextButton(
                            onClick = {
                                PasswordGeneratorService.sessionHistory.clear()
                                history = emptyList()
                            },
                            modifier = Modifier.testTag("btn_clear_gen_history")
                        ) {
                            Text(stringResource(R.string.gen_history_clear), fontSize = 12.sp)
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        history.take(5).forEach { entry ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = when (entry.mode) {
                                                GeneratorMode.PASSWORD -> Icons.Default.Key
                                                GeneratorMode.PASSPHRASE -> Icons.Default.TextFields
                                                GeneratorMode.PIN -> Icons.Default.Pin
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = entry.value,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            ClipboardSecurityManager.copySensitive(
                                                context = context,
                                                label = secretClipboardLabel,
                                                sensitiveText = entry.value,
                                                autoClearDurationSec = autoClearDurationSec
                                            )
                                            Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = stringResource(R.string.cd_copy_secret),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.btn_close))
                    }
                    if (onUseSecret != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onUseSecret(currentSecret)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("btn_gen_use_secret")
                        ) {
                            Text(stringResource(R.string.gen_btn_use_secret))
                        }
                    }
                }
            }
        }
    }
}
