package eu.kanade.presentation.yomikku

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

private val YomikkuBg = Color(0xFF0B0F17)
private val YomikkuSurface = Color(0xFF141B29)
private val YomikkuBorder = Color(0xFF23304A)
private val YomikkuBlue = Color(0xFF3B82F6)

@Composable
fun YomikkuReaderOverlay(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(10f),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(vertical = 24.dp)
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .fillMaxHeight(clampedProgress)
                    .clip(RoundedCornerShape(999.dp))
                    .background(YomikkuBlue),
            )
        }
    }
}

@Composable
fun YomikkuReaderHud(
    pillVisible: Boolean,
    drawerOpen: Boolean,
    mangaTitle: String?,
    chapterLabel: String,
    currentPage: Int,
    totalPages: Int,
    enabledPrevious: Boolean,
    enabledNext: Boolean,
    layoutModeIndex: Int,
    screenFitIndex: Int,
    brightness: Int,
    warmAmberEnabled: Boolean,
    autoScrollEnabled: Boolean,
    autoScrollSpeed: Float,
    onOpenDrawer: () -> Unit,
    onDismissAll: () -> Unit,
    onExit: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onOpenChapterList: () -> Unit,
    onSelectLayoutMode: (Int) -> Unit,
    onSelectScreenFit: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onToggleWarmAmber: (Boolean) -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
    onToggleAutoScroll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeTotal = totalPages.coerceAtLeast(1)
    val safeCurrent = currentPage.coerceIn(1, safeTotal)

    BackHandler(enabled = drawerOpen || pillVisible) {
        onDismissAll()
    }

    if (drawerOpen) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .zIndex(25f)
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissAll,
                ),
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                color = YomikkuBg.copy(alpha = 0.98f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header: <- Exit / manga title / x
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onExit) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Exit",
                                tint = Color.White,
                            )
                        }
                        Text(
                            text = mangaTitle ?: "Reader",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissAll) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close",
                                tint = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }

                    // Chapter Jump
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(YomikkuSurface)
                            .border(1.dp, YomikkuBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = onPreviousChapter, enabled = enabledPrevious) {
                            Icon(
                                imageVector = Icons.Outlined.SkipPrevious,
                                contentDescription = "Previous chapter",
                                tint = if (enabledPrevious) Color.White else Color.White.copy(alpha = 0.3f),
                            )
                        }
                        Text(
                            text = "$chapterLabel • $safeCurrent/$safeTotal",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onOpenChapterList)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                        IconButton(onClick = onNextChapter, enabled = enabledNext) {
                            Icon(
                                imageVector = Icons.Outlined.SkipNext,
                                contentDescription = "Next chapter",
                                tint = if (enabledNext) Color.White else Color.White.copy(alpha = 0.3f),
                            )
                        }
                    }

                    // Layout Mode
                    DrawerSectionLabel("Layout Mode")
                    val layoutModes = listOf("Manga RTL", "LTR Paged", "Webtoon Strip", "2-Page Spread")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        layoutModes.forEachIndexed { index, label ->
                            YomikkuPill(
                                label = label,
                                selected = layoutModeIndex == index,
                                onClick = { onSelectLayoutMode(index) },
                            )
                        }
                    }

                    // Screen Fit
                    DrawerSectionLabel("Screen Fit")
                    val fitModes = listOf("Fit", "Width", "Crop")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        fitModes.forEachIndexed { index, label ->
                            YomikkuPill(
                                label = label,
                                selected = screenFitIndex == index,
                                onClick = { onSelectScreenFit(index) },
                            )
                        }
                    }

                    // Brightness
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DrawerSectionLabel("Brightness")
                        Text(
                            text = "$brightness%",
                            style = MaterialTheme.typography.labelSmall,
                            color = YomikkuBlue,
                        )
                    }
                    Slider(
                        value = brightness.toFloat(),
                        onValueChange = { onBrightnessChange(it.toInt()) },
                        valueRange = -100f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = YomikkuBlue,
                            activeTrackColor = YomikkuBlue,
                            inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                        ),
                    )

                    // Warm Amber Filter
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Warm Amber Filter",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                        Switch(
                            checked = warmAmberEnabled,
                            onCheckedChange = onToggleWarmAmber,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = YomikkuBlue,
                            ),
                        )
                    }

                    // Auto-Scroll
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DrawerSectionLabel("Auto-Scroll Speed")
                        Text(
                            text = "${"%.1f".format(autoScrollSpeed)}x",
                            style = MaterialTheme.typography.labelSmall,
                            color = YomikkuBlue,
                        )
                    }
                    Slider(
                        value = autoScrollSpeed,
                        onValueChange = onAutoScrollSpeedChange,
                        valueRange = 0.5f..5f,
                        colors = SliderDefaults.colors(
                            thumbColor = YomikkuBlue,
                            activeTrackColor = YomikkuBlue,
                            inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                        ),
                    )
                    Button(
                        onClick = onToggleAutoScroll,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (autoScrollEnabled) Color(0xFFDC2626) else YomikkuBlue,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                    ) {
                        Text(
                            text = if (autoScrollEnabled) "Stop Auto-Scroll" else "Start Auto-Scroll",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    } else if (pillVisible) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .zIndex(20f)
                .navigationBarsPadding()
                .padding(end = 14.dp, bottom = 14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = YomikkuBg.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .border(1.dp, YomikkuBorder, RoundedCornerShape(999.dp))
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenDrawer),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "$chapterLabel • Page $safeCurrent/$safeTotal",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Reader settings",
                        tint = YomikkuBlue,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.7f),
    )
}

@Composable
private fun YomikkuPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) YomikkuBlue else YomikkuSurface,
        modifier = Modifier
            .border(
                width = 1.dp,
                color = if (selected) YomikkuBlue else YomikkuBorder,
                shape = RoundedCornerShape(999.dp),
            )
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}
