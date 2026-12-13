package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberDarkInk
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldBright
import com.example.ui.theme.AmberGoldDeep
import com.example.ui.theme.LocalLogisticsPalette
import kotlin.math.abs
import kotlin.math.roundToInt

data class SiphonTabItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Schwebende Navigationsleiste inspiriert von siphon_scaffold.dart:
 * Federanimierte Amber-Pille + runder Hell/Dunkel-Umschalter mit sauberem Navigation-Bar-Inset.
 */
@Composable
fun SiphonFloatingBottomBar(
    items: List<SiphonTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLogisticsPalette.current
    val animatedPos by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "siphon_pill_pos"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Haupt-Pillenleiste
        Box(
            modifier = Modifier
                .weight(1f)
                .height(62.dp)
                .shadow(12.dp, RoundedCornerShape(36.dp), clip = false)
                .clip(RoundedCornerShape(36.dp))
                .background(palette.glassSurface)
                .border(
                    width = if (palette.isHighContrast) 2.dp else 1.dp,
                    color = palette.glassBorder,
                    shape = RoundedCornerShape(36.dp)
                )
                .padding(5.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val count = items.size.coerceAtLeast(1)
                val totalWidthPx = constraints.maxWidth.toFloat()
                val itemWidthPx = totalWidthPx / count
                val distance = abs(animatedPos - selectedIndex)
                val stretchPx = (distance * 28f).coerceIn(0f, 36f)
                val indicatorWidthPx = (itemWidthPx + stretchPx).coerceAtMost(totalWidthPx)
                val indicatorLeftPx = ((animatedPos * itemWidthPx) - (stretchPx / 2f))
                    .coerceIn(0f, (totalWidthPx - indicatorWidthPx).coerceAtLeast(0f))

                // Amber-Pille mit Verlauf
                Box(
                    modifier = Modifier
                        .offset { IntOffset(indicatorLeftPx.roundToInt(), 0) }
                        .width(with(androidx.compose.ui.platform.LocalDensity.current) { indicatorWidthPx.toDp() })
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(30.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(AmberGoldBright, AmberGold, AmberGoldDeep)
                            )
                        )
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    items.forEachIndexed { index, item ->
                        val isSelected = index == selectedIndex
                        val contentColor = if (isSelected) {
                            AmberDarkInk
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(30.dp))
                                .clickable { onSelect(index) }
                                .testTag("nav_tab_${item.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = item.label,
                                    color = contentColor,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Separater Theme-Toggle-Kreis (Mond / Sonne)
        Box(
            modifier = Modifier
                .size(62.dp)
                .shadow(10.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(palette.glassSurface)
                .border(
                    width = if (palette.isHighContrast) 2.dp else 1.dp,
                    color = palette.glassBorder,
                    shape = CircleShape
                )
                .clickable(onClick = onToggleTheme)
                .testTag("theme_toggle_button"),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = palette.isDark,
                label = "theme_icon_anim"
            ) { dark ->
                Icon(
                    imageVector = if (dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    contentDescription = "Hell- oder Dunkelmodus umschalten",
                    tint = if (dark) AmberGoldBright else Color(0xFF1F1405),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
