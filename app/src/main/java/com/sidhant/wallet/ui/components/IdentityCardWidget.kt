package com.sidhant.wallet.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sidhant.wallet.data.IdentityCard

@Composable
fun IdentityCardWidget(
    identity: IdentityCard,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val (baseColor, isLight, gradient, rimBorder) = remember(identity.color) {
        val base = resolveIdentityBaseColor(identity.color)
        val light = androidx.core.graphics.ColorUtils.calculateLuminance(
            android.graphics.Color.rgb(
                (base.red * 255).toInt(),
                (base.green * 255).toInt(),
                (base.blue * 255).toInt()
            )
        ) > 0.55
        IdentityStyleCache(base, light, cardSurfaceGradient(base, light), cardSurfaceRimBorder(light))
    }
    val inkColor = if (isLight) Color(0xFF09090B) else Color(0xFFFAFAFA)
    val shape = RoundedCornerShape(22.dp)

    val maskedValue = if (identity.value.length > 4) {
        "••••  ${identity.value.takeLast(4)}"
    } else {
        identity.value
    }

    Box(
        modifier = modifier
            .pressScale()
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = baseColor.copy(alpha = 0.36f),
                spotColor = baseColor.copy(alpha = 0.42f)
            )
            .clip(shape)
            .background(gradient)
            .border(1.dp, rimBorder, shape)
            .clickable { onClick() }
    ) {
        CardSurfaceBackdrop(
            baseColor = baseColor,
            isLight = isLight,
            modifier = Modifier.matchParentSize()
        )

        Icon(
            imageVector = Icons.Default.Badge,
            contentDescription = null,
            tint = inkColor.copy(alpha = if (isLight) 0.06f else 0.05f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 10.dp)
                .size(64.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(inkColor.copy(alpha = if (isLight) 0.09f else 0.12f))
                        .border(0.5.dp, inkColor.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = identity.cardType.uppercase(),
                        color = inkColor.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        maxLines = 1
                    )
                }

                Icon(
                    imageVector = Icons.Default.Badge,
                    contentDescription = null,
                    tint = inkColor.copy(alpha = 0.45f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = identity.name,
                color = inkColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = maskedValue,
                color = inkColor.copy(alpha = 0.72f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun resolveIdentityBaseColor(colorCode: String?): Color {
    if (!colorCode.isNullOrEmpty()) {
        val clean = colorCode.trim().removePrefix("#")
        if (clean.length == 6) {
            val rgb = clean.toLongOrNull(16)
            if (rgb != null) {
                return Color(
                    android.graphics.Color.rgb(
                        ((rgb shr 16) and 0xFF).toInt(),
                        ((rgb shr 8) and 0xFF).toInt(),
                        (rgb and 0xFF).toInt()
                    )
                )
            }
        }
    }
    return Color(0xFF161618)
}

private data class IdentityStyleCache(
    val baseColor: Color,
    val isLight: Boolean,
    val gradient: androidx.compose.ui.graphics.Brush,
    val rimBorder: androidx.compose.ui.graphics.Brush
)
