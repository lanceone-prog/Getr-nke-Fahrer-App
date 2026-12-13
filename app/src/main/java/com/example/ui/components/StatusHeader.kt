package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Tour
import com.example.data.service.DeviceHardwareStatus
import com.example.ui.theme.LocalLogisticsPalette

@Composable
fun StatusHeader(
    title: String,
    tour: Tour?,
    hardwareStatus: DeviceHardwareStatus,
    onToggleHighContrast: () -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    extraActions: @Composable (() -> Unit)? = null
) {
    val palette = LocalLogisticsPalette.current

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (palette.isHighContrast) 0.dp else 3.dp,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onNavigateBack != null) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("header_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Zurück"
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (tour != null) {
                        Text(
                            text = "Fahrer: ${tour.fahrerName} (#${tour.fahrerNummer}) · ${tour.tourId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Echte Hardware-Status-Pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HardwareStatusPill(
                        icon = if (hardwareStatus.isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                        contentDescription = if (hardwareStatus.isOnline) "Netz online" else "Offline",
                        active = hardwareStatus.isOnline
                    )
                    HardwareStatusPill(
                        icon = if (hardwareStatus.isGpsEnabled) Icons.Rounded.GpsFixed else Icons.Rounded.GpsOff,
                        contentDescription = if (hardwareStatus.isGpsEnabled) "GPS aktiv" else "GPS aus",
                        active = hardwareStatus.isGpsEnabled
                    )
                    HardwareStatusPill(
                        icon = Icons.Rounded.Print,
                        contentDescription = if (hardwareStatus.isPrintReady) "Druckdienst bereit" else "Kein Druckdienst",
                        active = hardwareStatus.isPrintReady
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onToggleHighContrast,
                    modifier = Modifier.testTag("high_contrast_toggle")
                ) {
                    Icon(
                        imageVector = if (palette.isHighContrast) Icons.Rounded.Contrast else Icons.Rounded.WbSunny,
                        contentDescription = "Sonnenlicht-Kontrast umschalten",
                        tint = if (palette.isHighContrast) MaterialTheme.colorScheme.primary else palette.amberAccent
                    )
                }

                extraActions?.invoke()
            }
        }
    }
}

@Composable
private fun HardwareStatusPill(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean
) {
    val palette = LocalLogisticsPalette.current
    val tint = if (active) palette.doneTint else palette.alertTint
    val bg = if (active) palette.doneSurface else palette.alertSurface

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                width = if (palette.isHighContrast) 1.dp else 0.5.dp,
                color = tint.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
fun StatusChipBadge(
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Text(
        text = label,
        color = contentColor,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}
