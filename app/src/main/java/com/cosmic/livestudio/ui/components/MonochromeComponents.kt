package com.cosmic.livestudio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cosmic.livestudio.ui.theme.CosmicColors
import com.cosmic.livestudio.ui.theme.CosmicType

// ------------------------------------------------------------
// Monochrome reusable components (desain.html parity)
// ------------------------------------------------------------

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .background(CosmicColors.SurfaceCard)
            .border(1.dp, CosmicColors.BorderSubtle, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp)),
        content = content
    )
}

// Monospace small-caps label
@Composable
fun MonoLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = CosmicType.monoLabel,
        fontFamily = CosmicType.jetBrainsMono
    )
}

// Monospace input field (dark OLED background, white accent border)
@Composable
fun MonoInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    singleLine: Boolean = true,
    maxLines: Int = 1
) {
    var displayText by remember { mutableStateOf(value) }
    androidx.compose.foundation.text.BasicTextField(
        value = displayText,
        onValueChange = { newText ->
            displayText = newText
            onValueChange(newText)
        },
        modifier = modifier
            .background(CosmicColors.BgPureBlack)
            .border(
                1.dp,
                if (enabled) CosmicColors.BorderAccent else CosmicColors.BorderSubtle,
                RoundedCornerShape(12.dp)
            )
            .clip(RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        textStyle = CosmicType.mono,
        decorationBox = { innerField ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = {
                    if (displayText.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = CosmicType.mono.copy(color = CosmicColors.TextMuted),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 14.dp, top = 12.dp)
                                .wrapContentSize()
                                .zIndex(1f)
                        }
                    }
                    innerField()
                }
            )
        },
        enabled = enabled,
        singleLine = singleLine,
        maxLines = maxLines
    )
}

// Read-only monospace target IP field
@Composable
fun MonoReadOnly(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = CosmicColors.TextSecondary
) {
    Text(
        text = text,
        modifier = modifier
            .background(CosmicColors.BgPureBlack.copy(alpha = 0.7f))
            .border(1.dp, CosmicColors.BorderSubtle, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        style = CosmicType.mono.copy(color = color),
        fontFamily = CosmicType.jetBrainsMono
    )
}

// Monochrome toggle switch (ON = white bg + black knob; OFF = dark bg + gray knob)
@Composable
fun MonochromeSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var isChecked by remember { mutableStateOf(checked) }
    val knobOffset = if (isChecked) 20.dp else 0.dp

    Box(
        modifier = modifier
            .size(44.dp, 24.dp)
            .background(
                if (isChecked) CosmicColors.AccentWhite else CosmicColors.SwitchOffBg
            )
            .border(
                if (isChecked) 0.dp else 1.dp,
                CosmicColors.SwitchOffBorder,
                RoundedCornerShape(12.dp)
            )
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                onCheckedChange(!isChecked)
                isChecked = !isChecked
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .size(16.dp, 16.dp)
                .background(if (isChecked) Color.Black else CosmicColors.SwitchOffKnob)
                .clip(RoundedCornerShape(8.dp))
                .offset(x = knobOffset, y = 0.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
        )
    }
}

// Feature toggle row (label + description + switch)
@Composable
fun FeatureToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = CosmicType.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                color = CosmicColors.TextPrimary
            )
            Text(
                text = description,
                style = CosmicType.label,
                color = CosmicColors.TextSecondary
            )
        }
        MonochromeSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
        )
    }
}

// Segmented pill selector (resolution / fps)
@Composable
fun SegmentedPills(
    items: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .background(CosmicColors.BgPureBlack)
                .border(1.dp, CosmicColors.BorderSubtle, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp))
                .padding(2.dp)
        ) {
            items.forEach { item ->
                val isSelected = item == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(4.dp)
                        .clickable { onSelect(item) }
                        .background(
                            if (isSelected) CosmicColors.AccentWhite else Color.Transparent
                        )
                        .clip(RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item,
                        style = CosmicType.button.copy(
                            color = if (isSelected) CosmicColors.AccentWhiteOnText else CosmicColors.TextMuted,
                            fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium
                        ),
                        fontFamily = CosmicType.jetBrainsMono
                    )
                }
            }
        }
    }
}

// Primary full-width CTA button (white bg, black bold text)
@Composable
fun PrimaryCtaButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .background(
                if (enabled) CosmicColors.AccentWhite else CosmicColors.SwitchOffBg
            )
            .clip(RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = CosmicType.button.copy(
                color = if (enabled) CosmicColors.AccentWhiteOnText else CosmicColors.TextMuted
            ),
            fontFamily = CosmicType.jetBrainsMono
        )
    }
}

// Status pill (DISCONNECTED / PAIRED / STREAMING) with dot
@Composable
fun StatusPill(
    status: String,
    modifier: Modifier = Modifier
) {
    val (background, dotColor, textColor) = when (status) {
        "STREAMING" -> Triple(CosmicColors.AccentWhite, Color.Black, CosmicColors.AccentWhiteOnText)
        "PAIRED" -> Triple(CosmicColors.SurfaceElevated, CosmicColors.TextPrimary, CosmicColors.TextPrimary)
        else -> Triple(CosmicColors.SurfaceElevated, CosmicColors.StatusDotDisconnected, CosmicColors.TextMuted)
    }
    Row(
        modifier = modifier
            .background(background)
            .border(1.dp, CosmicColors.BorderSubtle, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(6.dp, 6.dp)
                .background(dotColor)
                .clip(RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = status,
            style = CosmicType.status.copy(color = textColor),
            fontFamily = CosmicType.jetBrainsMono
        )
    }
}

// Saved host chip
@Composable
fun SavedHostChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                if (selected) CosmicColors.AccentWhite else CosmicColors.SurfaceCard
            )
            .border(
                if (selected) 0.dp else 1.dp,
                CosmicColors.BorderSubtle,
                RoundedCornerShape(12.dp)
            )
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = CosmicType.mono.copy(
                color = if (selected) CosmicColors.AccentWhiteOnText else CosmicColors.TextPrimary,
                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium
            ),
            fontFamily = CosmicType.jetBrainsMono
        )
    }
}

// Bitrate slider value readout
@Composable
fun BitrateReadout(value: Float, modifier: Modifier = Modifier) {
    Text(
        text = "${value.toInt()} Mbps",
        modifier = modifier
            .background(CosmicColors.BgPureBlack)
            .border(1.dp, CosmicColors.BorderSubtle, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = CosmicType.monoCode,
        fontFamily = CosmicType.jetBrainsMono,
        color = CosmicColors.TextPrimary
    )
}

// Section header (title + optional right badge/content)
@Composable
fun SectionHeader(
    title: String,
    subtitle: String = "",
    rightContent: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = subtitle.uppercase(),
                style = CosmicType.subtitle,
                fontFamily = CosmicType.jetBrainsMono
            )
            Text(
                text = title,
                style = CosmicType.heading.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                fontFamily = CosmicType.jetBrainsMono,
                color = CosmicColors.TextPrimary
            )
        }
        rightContent?.invoke()
    }
}
