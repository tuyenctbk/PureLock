package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.hypot

@Composable
fun PatternGridDrawer(
    selectedNodes: List<Int>,
    hidePath: Boolean,
    hapticEnabled: Boolean = true,
    onNodeSelected: (Int) -> Unit,
    onPatternCompleted: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val lineColor = if (hidePath) Color.Transparent else primaryColor
    val haptic = LocalHapticFeedback.current

    val latestSelectedNodes by rememberUpdatedState(selectedNodes)
    val latestOnNodeSelected by rememberUpdatedState(onNodeSelected)
    val latestOnPatternCompleted by rememberUpdatedState(onPatternCompleted)
    val latestHapticEnabled by rememberUpdatedState(hapticEnabled)
    var activeFingerOffset by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier = Modifier
            .size(280.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        activeFingerOffset = offset
                        val node = getNodeAtOffset(offset, size.width, size.height)
                        if (node != null && !latestSelectedNodes.contains(node)) {
                            if (latestHapticEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnNodeSelected(node)
                        }
                    },
                    onDrag = { change, _ ->
                        activeFingerOffset = change.position
                        val node = getNodeAtOffset(change.position, size.width, size.height)
                        if (node != null && !latestSelectedNodes.contains(node)) {
                            if (latestHapticEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnNodeSelected(node)
                        }
                    },
                    onDragEnd = {
                        activeFingerOffset = null
                        latestOnPatternCompleted()
                    },
                    onDragCancel = {
                        activeFingerOffset = null
                        latestOnPatternCompleted()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Draw path lines + live rubber-band trailing line on Canvas
        if (!hidePath && selectedNodes.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val colWidth = size.width / 3f
                val rowHeight = size.height / 3f

                fun getNodeOffset(index: Int): Offset {
                    val col = (index - 1) % 3
                    val row = (index - 1) / 3
                    return Offset(
                        x = col * colWidth + colWidth / 2f,
                        y = row * rowHeight + rowHeight / 2f
                    )
                }

                for (i in 0 until selectedNodes.size - 1) {
                    val start = getNodeOffset(selectedNodes[i])
                    val end = getNodeOffset(selectedNodes[i + 1])
                    drawLine(
                        color = lineColor,
                        start = start,
                        end = end,
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                val finger = activeFingerOffset
                if (finger != null) {
                    val lastNodeCenter = getNodeOffset(selectedNodes.last())
                    drawLine(
                        color = lineColor.copy(alpha = 0.55f),
                        start = lastNodeCenter,
                        end = Offset(
                            x = finger.x.coerceIn(0f, size.width),
                            y = finger.y.coerceIn(0f, size.height)
                        ),
                        strokeWidth = 5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Draw 3x3 Grid of Nodes
        Column(
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            for (row in 0..2) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    for (col in 0..2) {
                        val nodeIndex = row * 3 + col + 1
                        val isSelected = selectedNodes.contains(nodeIndex)
                        val ringSize by animateDpAsState(
                            targetValue = if (isSelected) 34.dp else 16.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "PatternNodeSize_$nodeIndex"
                        )

                        Box(
                            modifier = Modifier
                                .size(56.dp) // Large tactile touch area
                                .clip(CircleShape)
                                .clickable { onNodeSelected(nodeIndex) },
                            contentAlignment = Alignment.Center
                        ) {
                            // Outer pulsing ring + inner solid dot
                            Box(
                                modifier = Modifier
                                    .size(ringSize)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected && !hidePath) primaryColor.copy(alpha = 0.25f)
                                        else if (isSelected && hidePath) tertiaryColor.copy(alpha = 0.25f)
                                        else Color.Transparent
                                    )
                                    .border(
                                        width = 2.dp,
                                        color = if (isSelected && !hidePath) primaryColor
                                        else if (isSelected && hidePath) tertiaryColor
                                        else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected && !hidePath) primaryColor
                                            else if (isSelected && hidePath) tertiaryColor
                                            else MaterialTheme.colorScheme.outline
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun getNodeAtOffset(offset: Offset, width: Int, height: Int): Int? {
    if (width <= 0 || height <= 0) return null
    val colWidth = width / 3f
    val rowHeight = height / 3f

    val col = (offset.x / colWidth).toInt().coerceIn(0, 2)
    val row = (offset.y / rowHeight).toInt().coerceIn(0, 2)

    // Centered circular hit radius prevents diagonal swipes from accidentally clipping neighboring cells
    val centerX = col * colWidth + colWidth / 2f
    val centerY = row * rowHeight + rowHeight / 2f
    val hitRadius = minOf(colWidth, rowHeight) * 0.38f
    val dist = hypot((offset.x - centerX).toDouble(), (offset.y - centerY).toDouble()).toFloat()
    return if (dist <= hitRadius) row * 3 + col + 1 else null
}

@Composable
fun KnockCodeDrawer(
    masterKnock: String,
    enabled: Boolean = true,
    hapticEnabled: Boolean = true,
    onUnlock: () -> Unit,
    onFailed: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var currentKnocks by remember { mutableStateOf(listOf<Int>()) }
    val knockFailedMsg = stringResource(R.string.lock_knock_incorrect)

    fun handleKnock(quadrant: Int) {
        if (!enabled) return
        val expected = masterKnock.split(',').mapNotNull { it.trim().toIntOrNull() }
        if (expected.isEmpty()) return

        if (hapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        val updated = currentKnocks + quadrant
        currentKnocks = updated

        if (updated.size >= expected.size) {
            if (updated == expected) {
                currentKnocks = emptyList()
                onUnlock()
            } else {
                currentKnocks = emptyList()
                onFailed(knockFailedMsg)
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.lock_knock_stealth_rhythm, currentKnocks.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.size(220.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f)) {
                    KnockQuadrant(
                        number = 1,
                        label = "I",
                        onClick = { handleKnock(1) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), thickness = 1.dp)
                    KnockQuadrant(
                        number = 2,
                        label = "II",
                        onClick = { handleKnock(2) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), thickness = 1.dp)
                Row(modifier = Modifier.weight(1f)) {
                    KnockQuadrant(
                        number = 3,
                        label = "III",
                        onClick = { handleKnock(3) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), thickness = 1.dp)
                    KnockQuadrant(
                        number = 4,
                        label = "IV",
                        onClick = { handleKnock(4) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        OutlinedButton(
            onClick = { currentKnocks = emptyList() },
            modifier = Modifier.testTag("btn_clear_knocks")
        ) {
            Text(stringResource(R.string.lock_knock_clear))
        }
    }
}

@Composable
private fun KnockQuadrant(
    number: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val tintColor by animateColorAsState(
        targetValue = if (isPressed) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(120),
        label = "KnockTint_$number"
    )
    val labelScale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "KnockScale_$number"
    )

    Box(
        modifier = modifier
            .background(tintColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag("knock_quadrant_$number"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = if (isPressed) FontWeight.SemiBold else FontWeight.Light,
            color = if (isPressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
            modifier = Modifier.graphicsLayer {
                scaleX = labelScale
                scaleY = labelScale
            }
        )
    }
}
