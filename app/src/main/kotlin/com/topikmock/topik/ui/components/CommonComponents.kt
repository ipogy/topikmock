package com.topikmock.topik.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.R
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

/** Visual state of an answer row during review mode. */
enum class ChoiceReviewState {
    NONE,
    CORRECT,
    WRONG
}

/** Palette bundle for a single [ChoiceOptionRow]. */
internal data class ChoiceColors(
    val bg: Color,
    val border: Color,
    val badgeBg: Color,
    val badgeFg: Color,
    val textColor: Color
)

@Composable
fun TopikMockTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.Background)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onBack != null) {
            TopBarIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onBack
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = AppColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions
        )
    }
}

@Composable
fun TopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = AppColors.TextPrimary,
    containerColor: Color = AppColors.Surface,
    borderColor: Color = AppColors.Border
) {
    Surface(
        modifier = Modifier.size(48.dp),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        IconButton(onClick = onClick) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint)
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    icon: ImageVector? = null,
    useMonospace: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = borderColor?.let { BorderStroke(1.dp, it) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                color = contentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = if (useMonospace) TabularNumberStyle else MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
fun ChoiceOptionRow(
    label: String,
    text: String?,
    isSelected: Boolean,
    isEliminated: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    reviewState: ChoiceReviewState = ChoiceReviewState.NONE,
    onToggleEliminate: (() -> Unit)? = null,
    compact: Boolean = false
) {
    val style = resolveChoiceColors(isSelected, isEliminated, reviewState)
    val minHeight = if (compact) 48.dp else 52.dp
    val borderWidth = if (isSelected || reviewState != ChoiceReviewState.NONE) 1.6.dp else 1.dp
    val textDecor = if (isEliminated && reviewState == ChoiceReviewState.NONE) {
        TextDecoration.LineThrough
    } else {
        TextDecoration.None
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .alpha(if (isEliminated && reviewState == ChoiceReviewState.NONE) 0.68f else 1f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(12.dp),
        color = style.bg,
        border = BorderStroke(borderWidth, style.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 28.dp else 30.dp)
                    .background(style.badgeBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(text = label, color = style.badgeFg, fontSize = 13.sp, style = TabularNumberStyle)
            }
            if (!text.isNullOrBlank()) {
                Text(
                    text = text,
                    color = style.textColor,
                    fontSize = if (compact) 13.sp else 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    textDecoration = textDecor,
                    modifier = Modifier.weight(1f)
                )
            }
            if (onToggleEliminate != null && reviewState == ChoiceReviewState.NONE) {
                StrikeOptionButton(isEliminated = isEliminated, onClick = onToggleEliminate)
            }
        }
    }
}

@Composable
private fun StrikeOptionButton(isEliminated: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.size(48.dp),
        shape = RoundedCornerShape(10.dp),
        color = AppColors.SurfaceAlt,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = if (isEliminated) Icons.Default.Refresh else Icons.Default.Close,
                contentDescription = stringResource(R.string.cd_strike),
                tint = AppColors.TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun resolveChoiceColors(
    isSelected: Boolean,
    isEliminated: Boolean,
    reviewState: ChoiceReviewState
): ChoiceColors = when {
    reviewState == ChoiceReviewState.CORRECT ->
        ChoiceColors(AppColors.TealBg, AppColors.Teal, AppColors.Teal, AppColors.OnPrimary, AppColors.TextPrimary)
    reviewState == ChoiceReviewState.WRONG ->
        ChoiceColors(AppColors.RoseBg, AppColors.Rose, AppColors.Rose, AppColors.OnPrimary, AppColors.Rose)
    isSelected -> ChoiceColors(
        AppColors.PrimaryBg,
        AppColors.Primary,
        AppColors.Primary,
        AppColors.OnPrimary,
        AppColors.PrimaryDark
    )
    isEliminated -> ChoiceColors(
        AppColors.SurfaceAlt,
        AppColors.Border,
        AppColors.BorderBright,
        AppColors.TextMuted,
        AppColors.TextMuted
    )
    else -> ChoiceColors(
        AppColors.Surface,
        AppColors.Border,
        AppColors.SurfaceAlt,
        AppColors.TextSecondary,
        AppColors.TextPrimary
    )
}

@Composable
fun AudioWaveIndicator(isPlaying: Boolean) {
    val heights = listOf(10.dp, 18.dp, 24.dp, 14.dp, 22.dp, 16.dp, 12.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        heights.forEachIndexed { idx, h ->
            val color = if (isPlaying && idx % 2 == 0) AppColors.Primary else AppColors.PrimaryBorder
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(if (isPlaying) h else 8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}
