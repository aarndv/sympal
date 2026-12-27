package com.example.sympal.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.sympal.R
import com.example.sympal.ui.theme.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun diaryDate(iso: String, pattern: String = "MMM d, yyyy"): String =
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

internal fun diaryTime(value: String): String =
    LocalTime.parse(value).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))

@Composable
internal fun DiaryCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = SymPalCard, shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, SymPalBorder)
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
internal fun SectionTitle(title: String, action: String? = null, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (action != null && onClick != null) {
            TextButton(onClick, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(action, style = MaterialTheme.typography.titleSmall)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun IconBadge(icon: ImageVector, container: Color = SymPalAqua, tint: Color = SymPalOcean) {
    Surface(shape = RoundedCornerShape(13.dp), color = container, modifier = Modifier.size(40.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
internal fun DiaryRow(
    icon: ImageVector, title: String, detail: String? = null,
    container: Color = SymPalAqua, tint: Color = SymPalOcean,
    onClick: (() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge(icon, container, tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = SymPalInk)
                if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = SymPalMuted)
            }
            if (onClick != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = SymPalMuted)
        }
    }
    if (onClick == null) content()
    else Surface(onClick = onClick, shape = MaterialTheme.shapes.small, color = Color.Transparent, content = content)
}

private val severityLabels = listOf("Mild", "Noticeable", "Moderate", "Strong", "Severe")

@Composable
internal fun SeverityScale(severity: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            severityLabels.forEachIndexed { index, label ->
                val level = index + 1
                val selected = severity == level
                val background by animateColorAsState(if (selected) SymPalOcean else SymPalCard, label = "Severity")
                Surface(
                    selected = selected, onClick = { onSelect(level) },
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).semantics {
                        role = Role.RadioButton
                        contentDescription = "$level of 5, $label"
                    },
                    shape = MaterialTheme.shapes.medium,
                    color = background,
                    contentColor = if (selected) Color.White else SymPalInk,
                    border = BorderStroke(1.dp, if (selected) SymPalOcean else SymPalUnlogged)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("$level", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Mild", style = MaterialTheme.typography.bodySmall, color = SymPalMuted)
            if (severity in 2..4) Text(severityLabels[severity - 1], style = MaterialTheme.typography.titleSmall, color = SymPalOcean)
            Text("Severe", style = MaterialTheme.typography.bodySmall, color = SymPalMuted)
        }
    }
}

@Composable
internal fun SymPalLoadingCard(
    title: String,
    subtitle: String,
    aiIcon: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "LoadingPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseScale"
    )
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SymPalCard,
        border = BorderStroke(1.dp, SymPalBorder),
        shadowElevation = 6.dp,
        modifier = Modifier.widthIn(min = 260.dp, max = 320.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .scale(pulse)
                        .background(if (aiIcon) SymPalMint else SymPalAqua, CircleShape)
                )
                CircularProgressIndicator(
                    modifier = Modifier.size(66.dp),
                    color = SymPalTeal,
                    trackColor = SymPalAqua,
                    strokeWidth = 3.5.dp,
                    strokeCap = StrokeCap.Round
                )
                Surface(shape = CircleShape, color = SymPalCard, modifier = Modifier.size(46.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        if (aiIcon) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = SymPalOcean,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Image(
                                painter = painterResource(R.drawable.sympal_mark),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = SymPalInk,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SymPalMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun SymPalLoadingDialog(
    title: String,
    subtitle: String,
    aiIcon: Boolean = true
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        SymPalLoadingCard(title = title, subtitle = subtitle, aiIcon = aiIcon)
    }
}
