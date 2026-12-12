package com.sidhant.wallet.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sidhant.wallet.R
import com.sidhant.wallet.data.WalletCard

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.sharedCardElement(key: Any?): Modifier = composed {
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = LocalAnimatedVisibilityScope.current
    if (key != null && sharedScope != null && animScope != null) {
        with(sharedScope) {
            this@composed.sharedElement(
                rememberSharedContentState(key = key),
                animatedVisibilityScope = animScope
            )
        }
    } else {
        this
    }
}

fun Modifier.pressScale(targetScale: Float = 0.97f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                waitForUpOrCancellation()
                pressed = false
            }
        }
}

@Composable
fun GlassCard(
    card: WalletCard,
    modifier: Modifier = Modifier,
    maskNumber: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val (baseColor, isLightCard, rimBorder, gradient) = remember(card.color) {
        val base = resolveCardBaseColor(card.color)
        val isLight = androidx.core.graphics.ColorUtils.calculateLuminance(
            android.graphics.Color.rgb(
                (base.red * 255).toInt(),
                (base.green * 255).toInt(),
                (base.blue * 255).toInt()
            )
        ) > 0.55
        CardStyleCache(base, isLight, cardSurfaceRimBorder(isLight), cardSurfaceGradient(base, isLight))
    }
    val inkColor = if (isLightCard) Color(0xFF09090B) else Color(0xFFFAFAFA)
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .pressScale()
            .fillMaxWidth()
            .aspectRatio(1.586f)
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = baseColor.copy(alpha = 0.38f),
                spotColor = baseColor.copy(alpha = 0.45f)
            )
            .clip(shape)
            .background(gradient)
            .border(1.dp, rimBorder, shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        CardSurfaceBackdrop(baseColor = baseColor, isLight = isLightCard)
        CardFrontContent(card = card, maskNumber = maskNumber, inkColor = inkColor)
    }
}

@Composable
private fun CardFrontContent(card: WalletCard, maskNumber: Boolean, inkColor: Color) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(inkColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    tint = inkColor.copy(alpha = 0.78f),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = 90f }
                )
            }

            NetworkLogo(network = card.network, size = 38, tint = inkColor.copy(alpha = 0.90f))
        }

        Spacer(modifier = Modifier.weight(1f))

        val groups = if (maskNumber) {
            val digits = card.number.filter { it.isDigit() }
            if (digits.length >= 4) {
                listOf("••••", "••••", "••••", digits.takeLast(4))
            } else {
                card.number.replace(" ", "").chunked(4)
            }
        } else {
            card.number.replace(" ", "").chunked(4)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (groups.size >= 4) Arrangement.SpaceBetween else Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (group in groups) {
                Text(
                    text = group,
                    color = inkColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = card.name,
                color = inkColor.copy(alpha = 0.88f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )

            Text(
                text = formatExpiryDate(card.expiry),
                color = inkColor.copy(alpha = 0.72f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
fun NetworkLogo(network: String?, size: Int = 28, tint: Color = Color.White.copy(alpha = 0.85f)) {
    val resId = when (network?.lowercase()) {
        "visa" -> R.drawable.visa
        "mastercard" -> R.drawable.mastercard
        "rupay" -> R.drawable.rupay
        "amex", "american express" -> R.drawable.amex
        "discover" -> R.drawable.discover
        "unionpay", "union pay" -> R.drawable.unionpay
        else -> null
    }

    if (resId != null) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = network,
            modifier = Modifier
                .height(size.dp)
                .width((size * 1.6f).dp),
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(tint)
        )
    } else {
        Icon(
            imageVector = Icons.Default.CreditCard,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size.dp)
        )
    }
}

fun formatCardNumber(num: String): String {
    val clean = num.replace(" ", "")
    return clean.chunked(4).joinToString("  ")
}

fun formatExpiryDate(expiry: String): String {
    val clean = expiry.filter { it.isDigit() }
    return if (clean.length in 3..4) "${clean.substring(0, 2)}/${clean.substring(2)}" else expiry
}

private fun resolveCardBaseColor(colorCode: String?): Color {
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
    return when (colorCode?.lowercase()) {
        "blue" -> Color(0xFF14233B)
        "purple" -> Color(0xFF221933)
        "crimson", "red" -> Color(0xFF3A1519)
        "emerald", "green" -> Color(0xFF102820)
        "gold" -> Color(0xFF2E261A)
        "rose" -> Color(0xFF351B23)
        else -> Color(0xFF161618)
    }
}

private val cardNoiseBitmap: ImageBitmap by lazy {
    val size = 64
    val pixels = IntArray(size * size)
    var seed = 0x13579BDF
    for (i in pixels.indices) {
        seed = seed * 1664525 + 1013904223
        val v = (seed ushr 24) and 0xFF
        pixels[i] = android.graphics.Color.argb(255, v, v, v)
    }
    android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888)
        .asImageBitmap()
}

private val cardNoiseBrush: ShaderBrush by lazy {
    ShaderBrush(ImageShader(cardNoiseBitmap, TileMode.Repeated, TileMode.Repeated))
}

private fun shiftCardColor(base: Color, hueDelta: Float, lightDelta: Float): Color {
    val baseInt = android.graphics.Color.rgb(
        (base.red * 255).toInt(),
        (base.green * 255).toInt(),
        (base.blue * 255).toInt()
    )
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(baseInt, hsl)
    hsl[0] = (hsl[0] + hueDelta + 360f) % 360f
    hsl[2] = (hsl[2] + lightDelta).coerceIn(0f, 1f)
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

fun cardSurfaceRimBorder(isLight: Boolean): Brush = Brush.verticalGradient(
    colors = listOf(
        if (isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.30f),
        if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.06f),
        if (isLight) Color.Black.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.25f)
    )
)

fun cardSurfaceGradient(base: Color, isLight: Boolean): Brush {
    val top = shiftCardColor(base, hueDelta = -8f, lightDelta = if (isLight) 0.06f else 0.08f)
    val bottom = shiftCardColor(base, hueDelta = 10f, lightDelta = if (isLight) -0.09f else -0.04f)
    return Brush.linearGradient(listOf(top, base, bottom))
}

@Composable
fun CardSurfaceBackdrop(
    baseColor: Color,
    isLight: Boolean,
    modifier: Modifier = Modifier
) {
    val highlightColor = remember(baseColor, isLight) {
        shiftCardColor(baseColor, hueDelta = -12f, lightDelta = if (isLight) 0.10f else 0.18f)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val topGlow = Brush.radialGradient(
                    colors = listOf(
                        highlightColor.copy(alpha = if (isLight) 0.55f else 0.42f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.20f, size.height * 0.12f),
                    radius = size.width * 0.85f
                )
                val bottomShade = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = if (isLight) 0.10f else 0.34f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.92f),
                    radius = size.width * 0.78f
                )
                val sheen = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = if (isLight) 0.20f else 0.07f),
                        Color.Transparent
                    ),
                    start = Offset(0f, size.height * 0.15f),
                    end = Offset(size.width * 0.85f, size.height * 0.75f)
                )
                val noiseAlpha = if (isLight) 0.035f else 0.045f
                onDrawBehind {
                    drawRect(brush = topGlow)
                    drawRect(brush = bottomShade)
                    drawRect(brush = sheen)
                    drawRect(
                        brush = cardNoiseBrush,
                        alpha = noiseAlpha,
                        blendMode = BlendMode.Overlay
                    )
                }
            }
    )
}

private data class CardStyleCache(
    val baseColor: Color,
    val isLight: Boolean,
    val rimBorder: Brush,
    val gradient: Brush
)

fun getCardGradient(colorCode: String?): Brush {
    val base = resolveCardBaseColor(colorCode)
    val baseInt = android.graphics.Color.rgb(
        (base.red * 255).toInt(),
        (base.green * 255).toInt(),
        (base.blue * 255).toInt()
    )
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(baseInt, hsl)
    return cardSurfaceGradient(base, hsl[2] > 0.5f)
}
