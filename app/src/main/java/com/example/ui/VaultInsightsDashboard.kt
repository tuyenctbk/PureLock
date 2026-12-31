package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.EncryptedVaultEntity
import com.example.service.HealthIssueType
import com.example.service.PasswordGeneratorService
import com.example.service.PasswordStrength
import com.example.service.VaultHealthAnalyzer
import com.example.service.VaultHealthIssue
import com.example.service.VaultHealthReport
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VaultInsightsDialog(
    vaultItems: List<EncryptedVaultEntity>,
    onDismiss: () -> Unit,
    onFixItem: ((EncryptedVaultEntity) -> Unit)? = null
) {
    val passwordService = remember { PasswordGeneratorService() }
    val healthReport = remember(vaultItems) {
        VaultHealthAnalyzer.analyze(vaultItems, passwordService = passwordService)
    }

    // Statistical calculations
    val totalCount = vaultItems.size
    val entropyList = remember(vaultItems) {
        vaultItems.map { passwordService.calculateEntropyBits(it.secretContent) }
    }
    val avgEntropy = remember(entropyList) {
        if (entropyList.isEmpty()) 0.0 else entropyList.average()
    }
    val strengthColor = remember(avgEntropy) {
        when {
            avgEntropy >= 75.0 -> Color(0xFF2E7D32)
            avgEntropy >= 55.0 -> Color(0xFF43A047)
            avgEntropy >= 35.0 -> Color(0xFFFB8C00)
            else -> Color(0xFFE53935)
        }
    }
    val avgStrengthLabel = stringResource(
        when {
            avgEntropy >= 75.0 -> R.string.insights_strength_very_strong
            avgEntropy >= 55.0 -> R.string.insights_strength_strong
            avgEntropy >= 35.0 -> R.string.insights_strength_fair
            else -> R.string.insights_strength_weak
        }
    )

    // Health Index (0 - 100%) driven by Password Health Audit when passwords exist, else entropy average
    val healthIndex = remember(healthReport, avgEntropy, totalCount) {
        when {
            totalCount == 0 -> 100
            healthReport.totalAuditedPasswords > 0 -> healthReport.overallScore
            else -> avgEntropy.coerceIn(0.0, 100.0).toInt()
        }
    }

    // Strength tier breakdown (half-open intervals to avoid floating-point gaps)
    val weakCount = remember(entropyList) { entropyList.count { it < 35.0 } }
    val fairCount = remember(entropyList) { entropyList.count { it >= 35.0 && it < 55.0 } }
    val goodCount = remember(entropyList) { entropyList.count { it >= 55.0 && it < 75.0 } }
    val strongCount = remember(entropyList) { entropyList.count { it >= 75.0 } }

    // Category breakdown mapped to localized strings
    val categoryLabelCounts = remember(vaultItems) {
        vaultItems.groupingBy {
            when (it.category.uppercase()) {
                "WORK" -> R.string.category_work
                "PERSONAL" -> R.string.category_personal
                "FINANCE" -> R.string.category_finance
                "PASSWORD" -> R.string.category_passwords
                "CREDENTIAL" -> R.string.category_credentials
                "PIN", "BANK_PIN" -> R.string.category_pins
                "CODE_2FA" -> R.string.vault_filter_2fa
                "API_KEY" -> R.string.category_api_keys
                "RECOVERY_KEY" -> R.string.category_recovery_keys
                "CARD" -> R.string.vault_filter_cards
                else -> R.string.vault_filter_notes
            }
        }.eachCount()
    }
    val categoryCounts = categoryLabelCounts.mapKeys { (resId, _) -> stringResource(resId) }

    // Timeline breakdown (Creation & update frequency)
    val (past24hCount, past7dCount, past30dCount, olderCount) = remember(vaultItems) {
        val now = System.currentTimeMillis()
        val oneDayMs = 24L * 60 * 60 * 1000
        val sevenDaysMs = 7L * oneDayMs
        val thirtyDaysMs = 30L * oneDayMs
        var c24 = 0
        var c7 = 0
        var c30 = 0
        var cOld = 0
        for (item in vaultItems) {
            val age = (now - item.timestamp).coerceAtLeast(0L)
            when {
                age <= oneDayMs -> c24++
                age <= sevenDaysMs -> c7++
                age <= thirtyDaysMs -> c30++
                else -> cOld++
            }
        }
        listOf(c24, c7, c30, cOld)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.92f)
            .testTag("dialog_vault_insights"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Analytics,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.vault_insights_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.vault_insights_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Key Metrics Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricStatCard(
                        title = stringResource(R.string.insights_metric_total_notes),
                        value = totalCount.toString(),
                        subtitle = stringResource(R.string.insights_metric_encrypted_at_rest),
                        icon = Icons.Default.Lock,
                        modifier = Modifier.weight(1f)
                    )
                    MetricStatCard(
                        title = stringResource(R.string.insights_metric_health_index),
                        value = "$healthIndex%",
                        subtitle = avgStrengthLabel,
                        icon = Icons.Default.Shield,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Actionable Password Health Audit Card (Weak / Reused / Stale + 1-tap Fix)
                PasswordHealthAuditCard(
                    report = healthReport,
                    onFixItem = onFixItem
                )

                // Section 1: Average Strength Gauge (D3 Circular Gauge Chart)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.insights_avg_entropy_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        D3StrengthGaugeChart(
                            avgEntropy = avgEntropy,
                            healthScore = healthIndex,
                            strengthLabel = avgStrengthLabel,
                            strengthColor = strengthColor,
                            modifier = Modifier
                                .size(160.dp)
                                .padding(vertical = 8.dp)
                        )

                        Text(
                            text = if (totalCount > 0) {
                                if (avgEntropy >= 60.0) stringResource(R.string.insights_entropy_summary_high, avgEntropy)
                                else stringResource(R.string.insights_entropy_summary_low, avgEntropy)
                            } else stringResource(R.string.insights_entropy_summary_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Section 2: Password Strength Breakdown (D3 Multi-Bar Histogram)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = stringResource(R.string.insights_strength_breakdown),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        D3StrengthHistogram(
                            total = totalCount,
                            weak = weakCount,
                            fair = fairCount,
                            good = goodCount,
                            strong = strongCount
                        )
                    }
                }

                // Section 3: Category Distribution Donut Chart (D3 Donut Chart)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.PieChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = stringResource(R.string.insights_category_distribution),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (totalCount > 0) {
                            D3CategoryDonutChart(
                                categoryCounts = categoryCounts,
                                totalCount = totalCount,
                                modifier = Modifier
                                    .size(150.dp)
                                    .padding(vertical = 4.dp)
                            )

                            // Donut Chart Legend
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val palette = listOf(
                                    Color(0xFF3F51B5), Color(0xFF009688), Color(0xFFFF9800),
                                    Color(0xFFE91E63), Color(0xFF4CAF50), Color(0xFF9C27B0)
                                )
                                var colorIdx = 0
                                categoryCounts.forEach { (cat, count) ->
                                    val color = palette[colorIdx % palette.size]
                                    colorIdx++
                                    val pct = (count.toFloat() / totalCount * 100).toInt()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(color)
                                            )
                                            Text(
                                                text = cat,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Text(
                                            text = "$count ($pct%)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.insights_no_category_data),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    }
                }

                // Section 4: Usage & Storage Frequency Timeline Chart
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Timeline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = stringResource(R.string.insights_usage_frequency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        D3TimelineFrequencyChart(
                            total = totalCount,
                            past24h = past24hCount,
                            past7d = past7dCount,
                            past30d = past30dCount,
                            older = olderCount
                        )
                    }
                }

                // Security Audit Card
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.insights_zero_cloud_title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(R.string.insights_zero_cloud_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_close_vault_insights")
            ) {
                Text(stringResource(R.string.btn_close))
            }
        }
    )
}

@Composable
private fun MetricStatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Custom D3-Style Circular Gauge Chart drawn with Canvas.
 */
@Composable
private fun D3StrengthGaugeChart(
    avgEntropy: Double,
    healthScore: Int,
    strengthLabel: String,
    strengthColor: Color,
    modifier: Modifier = Modifier
) {
    val progress = (avgEntropy / 100.0).coerceIn(0.0, 1.0).toFloat()
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 14.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val arcSize = Size(diameter, diameter)
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)

            // Background Track Arc (240 degrees sweep)
            drawArc(
                color = trackColor,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Foreground Gradient Arc
            if (progress > 0.01f) {
                val sweep = 240f * progress
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color(0xFFE53935), // Weak (Red)
                            Color(0xFFFFB300), // Fair (Amber)
                            Color(0xFF43A047), // Strong (Green)
                            primaryColor
                        )
                    ),
                    startAngle = 150f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "%.1f".format(avgEntropy),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.insights_bits_avg),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = strengthLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = strengthColor
            )
        }
    }
}

/**
 * Custom D3-Style Strength Breakdown Histogram.
 */
@Composable
private fun D3StrengthHistogram(
    total: Int,
    weak: Int,
    fair: Int,
    good: Int,
    strong: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StrengthTierRow(
            label = stringResource(R.string.insights_tier_strong),
            count = strong,
            total = total,
            barColor = Color(0xFF43A047)
        )
        StrengthTierRow(
            label = stringResource(R.string.insights_tier_good),
            count = good,
            total = total,
            barColor = Color(0xFF00ACC1)
        )
        StrengthTierRow(
            label = stringResource(R.string.insights_tier_fair),
            count = fair,
            total = total,
            barColor = Color(0xFFFB8C00)
        )
        StrengthTierRow(
            label = stringResource(R.string.insights_tier_weak),
            count = weak,
            total = total,
            barColor = Color(0xFFE53935)
        )
    }
}

@Composable
private fun StrengthTierRow(
    label: String,
    count: Int,
    total: Int,
    barColor: Color
) {
    val fraction = if (total > 0) (count.toFloat() / total).coerceIn(0f, 1f) else 0f
    val pct = (fraction * 100).toInt()

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(text = "$count ($pct%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceAtLeast(if (count > 0) 0.04f else 0f))
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
        }
    }
}

/**
 * Custom D3-Style Category Donut Chart drawn with Canvas.
 */
@Composable
private fun D3CategoryDonutChart(
    categoryCounts: Map<String, Int>,
    totalCount: Int,
    modifier: Modifier = Modifier
) {
    val palette = listOf(
        Color(0xFF3F51B5), Color(0xFF009688), Color(0xFFFF9800),
        Color(0xFFE91E63), Color(0xFF4CAF50), Color(0xFF9C27B0)
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 22.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val arcSize = Size(diameter, diameter)
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)

            var startAngle = -90f
            var colorIdx = 0
            val gap = if (categoryCounts.size > 1) 2f else 0f
            categoryCounts.forEach { (_, count) ->
                val sweep = (count.toFloat() / totalCount.coerceAtLeast(1)) * 360f
                val color = palette[colorIdx % palette.size]
                colorIdx++

                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = (sweep - gap).coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
                startAngle += sweep
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "$totalCount",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.insights_items_count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Custom D3-Style Timeline Frequency Chart.
 */
@Composable
private fun D3TimelineFrequencyChart(
    total: Int,
    past24h: Int,
    past7d: Int,
    past30d: Int,
    older: Int
) {
    val periods = listOf(
        stringResource(R.string.insights_period_past_24h) to past24h,
        stringResource(R.string.insights_period_past_7d) to past7d,
        stringResource(R.string.insights_period_past_30d) to past30d,
        stringResource(R.string.insights_period_older) to older
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        periods.forEach { (label, count) ->
            val fraction = if (total > 0) (count.toFloat() / total).coerceIn(0f, 1f) else 0f
            val pct = (fraction * 100).toInt()

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = label, style = MaterialTheme.typography.bodySmall)
                    Text(text = "$count ($pct%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction.coerceAtLeast(if (count > 0) 0.04f else 0f))
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordHealthAuditCard(
    report: VaultHealthReport,
    onFixItem: ((EncryptedVaultEntity) -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_password_health_audit")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                        imageVector = Icons.Default.HealthAndSafety,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.vault_health_audit_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (report.activeTotpCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${report.activeTotpCount} 2FA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Summary counter chips for Weak / Reused / Stale
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HealthCategoryPill(
                    label = stringResource(R.string.vault_health_weak_label),
                    count = report.weakCount,
                    tint = Color(0xFFE53935),
                    modifier = Modifier.weight(1f)
                )
                HealthCategoryPill(
                    label = stringResource(R.string.vault_health_reused_label),
                    count = report.reusedCount,
                    tint = Color(0xFFFB8C00),
                    modifier = Modifier.weight(1f)
                )
                HealthCategoryPill(
                    label = stringResource(R.string.vault_health_stale_label),
                    count = report.staleCount,
                    tint = Color(0xFF00ACC1),
                    modifier = Modifier.weight(1f)
                )
            }

            when {
                report.totalAuditedPasswords == 0 -> {
                    Text(
                        text = stringResource(R.string.vault_health_no_passwords_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                report.issues.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.12f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.vault_health_all_clear_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.vault_health_all_clear_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        report.issues.take(5).forEach { issue ->
                            HealthIssueRow(
                                issue = issue,
                                onFixClick = onFixItem?.let { callback -> { callback(issue.item) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthCategoryPill(
    label: String,
    count: Int,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val activeTint = if (count > 0) tint else MaterialTheme.colorScheme.outline
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = activeTint.copy(alpha = if (count > 0) 0.14f else 0.08f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = activeTint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HealthIssueRow(
    issue: VaultHealthIssue,
    onFixClick: (() -> Unit)?
) {
    val reasonLabels = issue.reasons.map { reason ->
        when (reason) {
            HealthIssueType.WEAK -> stringResource(R.string.vault_health_weak_label)
            HealthIssueType.REUSED -> stringResource(R.string.vault_health_reused_count_format, issue.reuseCount)
            HealthIssueType.STALE -> stringResource(R.string.vault_health_stale_days_format, issue.ageDays)
        }
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("health_issue_row_${issue.item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = issue.item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = reasonLabels.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (onFixClick != null) {
                FilledTonalButton(
                    onClick = onFixClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("btn_fix_health_${issue.item.id}")
                ) {
                    Text(stringResource(R.string.vault_health_fix_btn), fontSize = 12.sp)
                }
            }
        }
    }
}
