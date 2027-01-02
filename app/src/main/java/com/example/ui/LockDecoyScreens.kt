package com.example.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

@Composable
fun CalculatorDisguiseView(
    masterPin: String,
    duressPin: String,
    onUnlock: () -> Unit,
    onDuress: () -> Unit,
    onCancel: () -> Unit,
    onSwitchToDirectLock: () -> Unit
) {
    var displayExpr by remember { mutableStateOf("") }
    var resultText by remember { mutableStateOf("0") }
    var hasEvaluated by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    fun handleEquals() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val cleanInput = displayExpr.trim()
        if (cleanInput.isNotEmpty() && cleanInput == masterPin) {
            onUnlock()
        } else if (duressPin.isNotBlank() && duressPin != masterPin && cleanInput == duressPin) {
            onDuress()
        } else if (cleanInput.isNotEmpty()) {
            resultText = evaluateCalculatorExpression(cleanInput)
            hasEvaluated = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.clickable { onSwitchToDirectLock() }
                ) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = stringResource(R.string.suite_decoy_calculator),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = { onSwitchToDirectLock() },
                    modifier = Modifier.testTag("btn_switch_from_calculator")
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = stringResource(R.string.lock_mode_pin),
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Calculation Display Surface
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = displayExpr.ifEmpty { " " },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    val displayResultText = if (resultText == "Error") {
                        stringResource(R.string.lock_calc_error)
                    } else {
                        resultText
                    }
                    val mainDisplayText = when {
                        displayExpr.isEmpty() -> "0"
                        hasEvaluated -> displayResultText
                        else -> displayExpr
                    }
                    AnimatedContent(
                        targetState = mainDisplayText,
                        transitionSpec = {
                            (fadeIn(tween(120)) + slideInVertically { it / 4 }) togetherWith
                                (fadeOut(tween(80)) + slideOutVertically { -it / 4 })
                        },
                        label = "CalculatorDisplayTransition"
                    ) { textToDisplay ->
                        Text(
                            text = textToDisplay,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            // Keypad Grid (4 columns)
            val buttons = listOf(
                listOf("C", "÷", "×", "⌫"),
                listOf("7", "8", "9", "-"),
                listOf("4", "5", "6", "+"),
                listOf("1", "2", "3", "%"),
                listOf("0", ".", "±", "=")
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                buttons.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { key ->
                            val isAction = key in listOf("=", "÷", "×", "-", "+", "%")
                            val isSpecial = key in listOf("C", "⌫", "±")
                            val isEquals = key == "="
                            val keyInteractionSource = remember { MutableInteractionSource() }
                            val isKeyPressed by keyInteractionSource.collectIsPressedAsState()
                            val keyScale by animateFloatAsState(
                                targetValue = if (isKeyPressed) 0.92f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessHigh
                                ),
                                label = "CalcKeyScale_$key"
                            )

                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (key) {
                                        "C" -> {
                                            displayExpr = ""
                                            resultText = "0"
                                            hasEvaluated = false
                                        }
                                        "⌫" -> {
                                            hasEvaluated = false
                                            if (displayExpr.isNotEmpty()) {
                                                displayExpr = displayExpr.dropLast(1)
                                            }
                                        }
                                        "±" -> {
                                            hasEvaluated = false
                                            if (displayExpr.startsWith("-")) {
                                                displayExpr = displayExpr.drop(1)
                                            } else if (displayExpr.isNotEmpty()) {
                                                displayExpr = "-$displayExpr"
                                            }
                                        }
                                        "=" -> handleEquals()
                                        else -> {
                                            resultText = "0"
                                            hasEvaluated = false
                                            displayExpr += key
                                        }
                                    }
                                },
                                interactionSource = keyInteractionSource,
                                shape = RoundedCornerShape(16.dp),
                                color = when {
                                    isEquals -> MaterialTheme.colorScheme.primary
                                    isAction -> MaterialTheme.colorScheme.secondaryContainer
                                    isSpecial -> MaterialTheme.colorScheme.surfaceVariant
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                border = if (!isEquals && !isAction) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .graphicsLayer {
                                        scaleX = keyScale
                                        scaleY = keyScale
                                    }
                                    .testTag("calc_key_$key")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isEquals || isAction) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            isEquals -> MaterialTheme.colorScheme.onPrimary
                                            isAction -> MaterialTheme.colorScheme.onSecondaryContainer
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        fontSize = if (key == "=") 22.sp else 18.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Discreet Home / Cancel Button
            TextButton(
                onClick = { onCancel() },
                modifier = Modifier
                    .padding(top = 4.dp)
                    .testTag("btn_calculator_cancel")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.lock_calc_exit), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FakeCrashDecoyView(
    appName: String,
    appIcon: Bitmap?,
    onCancel: () -> Unit,
    onBypass: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showReportToast by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onBypass()
                    }
                ) {
                    if (appIcon != null) {
                        Image(
                            bitmap = appIcon.asImageBitmap(),
                            contentDescription = appName,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.errorContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = appName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.lock_fake_crash_system_alert),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.lock_fake_crash_stopped, appName),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = stringResource(R.string.lock_fake_crash_exception_detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (showReportToast) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.lock_fake_crash_log_sent),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { showReportToast = true }
                    ) {
                        Text(stringResource(R.string.lock_fake_crash_send_feedback))
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = ButtonDefaults.shape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(ButtonDefaults.shape)
                            .combinedClickable(
                                onClick = { onCancel() },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onBypass()
                                }
                            )
                            .testTag("btn_fake_crash_close")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(stringResource(R.string.lock_fake_crash_close_app), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
