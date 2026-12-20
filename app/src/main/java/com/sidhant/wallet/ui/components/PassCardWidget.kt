package com.sidhant.wallet.ui.components

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sidhant.wallet.R
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.data.PassCard
import com.sidhant.wallet.util.BarcodeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val passBitmapCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

private fun defaultPassBackground(type: String): Color = when (type.lowercase()) {
    "boardingpass" -> Color(0xFF0F3D5E)
    "eventticket" -> Color(0xFF3B1D5E)
    "giftcard" -> Color(0xFF14532D)
    "storecard", "loyaltycard" -> Color(0xFF1E3A5F)
    "transit", "transitpass", "transitticket" -> Color(0xFF0E4D64)
    "coupon", "offer" -> Color(0xFF7C2D12)
    else -> Color(0xFF1F2937)
}

@Composable
private fun defaultPassSubtitle(type: String): String = when (type.lowercase()) {
    "boardingpass" -> stringResource(R.string.pass_sub_boarding_pass)
    "eventticket" -> stringResource(R.string.pass_sub_event_ticket)
    "giftcard" -> stringResource(R.string.pass_sub_gift_card)
    "storecard", "loyaltycard" -> stringResource(R.string.pass_sub_loyalty_card)
    "transit", "transitpass", "transitticket" -> stringResource(R.string.pass_sub_transit_pass)
    "coupon", "offer" -> stringResource(R.string.pass_sub_offer)
    else -> stringResource(R.string.pass_sub_pass)
}

private fun passTypeIcon(type: String): ImageVector = when (type.lowercase()) {
    "boardingpass" -> Icons.Default.Flight
    "eventticket" -> Icons.Default.Event
    "giftcard" -> Icons.Default.CardGiftcard
    "storecard", "loyaltycard" -> Icons.Default.Loyalty
    "transit", "transitpass", "transitticket" -> Icons.Default.DirectionsTransit
    "coupon", "offer" -> Icons.Default.LocalOffer
    else -> Icons.Default.ConfirmationNumber
}

private fun PassCard.field(vararg keys: String): String? {
    val map = fields ?: return null
    for (k in keys) {
        val exact = map[k]?.toString()?.trim()
        if (!exact.isNullOrEmpty()) return exact
        val ci = map.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value?.toString()?.trim()
        if (!ci.isNullOrEmpty()) return ci
    }
    for (k in keys) {
        val nk = k.lowercase().filter(Char::isLetterOrDigit)
        val normalized = map.entries.firstOrNull {
            it.key.lowercase().filter(Char::isLetterOrDigit) == nk
        }?.value?.toString()?.trim()
        if (!normalized.isNullOrEmpty()) return normalized
    }
    return null
}

@Composable
fun PassCardWidget(
    pass: PassCard,
    modifier: Modifier = Modifier,
    showBarcode: Boolean = true,
    crypto: CryptoManager? = null,
    onClick: () -> Unit
) {
    val style = remember(
        pass.backgroundColor,
        pass.foregroundColor,
        pass.labelColor,
        pass.type
    ) {
        val base = parseColor(pass.backgroundColor, defaultPassBackground(pass.type))
        val light = isColorLight(base)
        val txt = if (!pass.foregroundColor.isNullOrEmpty()) {
            parseColor(pass.foregroundColor, if (light) Color.Black else Color.White)
        } else {
            if (light) Color(0xFF111827) else Color.White
        }
        val lbl = if (!pass.labelColor.isNullOrEmpty()) {
            parseColor(pass.labelColor, txt.copy(alpha = 0.68f))
        } else {
            txt.copy(alpha = 0.68f)
        }
        val endColor = if (light) lerp(base, Color.Black, 0.06f) else lerp(base, Color.Black, 0.24f)
        PassStyleCache(
            baseColor = base,
            textColor = txt,
            labelColor = lbl,
            gradient = Brush.verticalGradient(listOf(base, endColor)),
            borderColor = txt.copy(alpha = if (light) 0.12f else 0.14f)
        )
    }

    val isRedeemed = pass.fields?.get("isRedeemed") == true
    val typeKey = pass.type.lowercase()
    val shape = RoundedCornerShape(28.dp)
    val isSquareBarcode = remember(pass.barcodeFormat) {
        BarcodeUtils.isSquareFormat(pass.barcodeFormat)
    }
    var barcodeBitmap by remember(pass.barcodeValue, pass.barcodeFormat) { mutableStateOf<Bitmap?>(null) }
    var showFullscreenBarcode by remember { mutableStateOf(false) }

    val logoPath = pass.fields?.get("logoImagePath")?.toString()?.takeIf { it.isNotBlank() }
    var logoBitmap by remember(logoPath, crypto) {
        mutableStateOf(logoPath?.let { passBitmapCache.get("logo:$it") })
    }

    LaunchedEffect(logoPath, crypto) {
        if (logoPath != null && crypto != null) {
            val key = "logo:$logoPath"
            val cached = passBitmapCache.get(key)
            if (cached != null) {
                logoBitmap = cached
            } else {
                logoBitmap = withContext(Dispatchers.IO) {
                    try {
                        crypto.decryptFileToBytes(logoPath)?.let { bytes ->
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { bmp ->
                                passBitmapCache.put(key, bmp)
                            }
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        } else {
            logoBitmap = null
        }
    }

    val barcodeEncoding = pass.fields?.get("barcodeEncoding")?.toString()
    val barcodeW = if (isSquareBarcode) 320 else 480
    val barcodeH = if (isSquareBarcode) 320 else 180
    val barcodeCacheKey = "bc:${pass.barcodeFormat}:${barcodeEncoding.orEmpty()}:${pass.barcodeValue}:${barcodeW}x${barcodeH}"
    LaunchedEffect(showBarcode, pass.barcodeValue, pass.barcodeFormat, barcodeEncoding) {
        if (showBarcode) {
            val cached = passBitmapCache.get(barcodeCacheKey)
            if (cached != null) {
                barcodeBitmap = cached
            } else {
                barcodeBitmap = withContext(Dispatchers.Default) {
                    BarcodeUtils.generateBarcodeBitmap(
                        content = pass.barcodeValue,
                        formatName = pass.barcodeFormat,
                        width = barcodeW,
                        height = barcodeH,
                        foregroundColor = android.graphics.Color.BLACK,
                        backgroundColor = android.graphics.Color.WHITE,
                        encoding = barcodeEncoding
                    )?.also { bmp ->
                        passBitmapCache.put(barcodeCacheKey, bmp)
                    }
                }
            }
        } else {
            barcodeBitmap = null
        }
    }

    val activeBarcode = barcodeBitmap
    if (showFullscreenBarcode && activeBarcode != null) {
        FullscreenBarcodeDialog(
            bitmap = activeBarcode,
            altText = pass.barcodeAltText,
            barcodeValue = pass.barcodeValue,
            isSquare = isSquareBarcode,
            onDismiss = { showFullscreenBarcode = false }
        )
    }

    val metadata = collectPassMetadata(pass, typeKey)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(style.gradient)
            .border(1.dp, style.borderColor, shape)
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isRedeemed) 0.6f else 1f)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val activeLogo = logoBitmap
                if (activeLogo != null) {
                    Image(
                        bitmap = activeLogo.asImageBitmap(),
                        contentDescription = pass.organizationName,
                        modifier = Modifier
                            .height(24.dp)
                            .widthIn(max = 96.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Icon(
                        imageVector = passTypeIcon(pass.type),
                        contentDescription = null,
                        tint = style.labelColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Text(
                    text = pass.organizationName,
                    color = style.labelColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (isRedeemed) {
                    Text(
                        text = stringResource(R.string.badge_redeemed),
                        color = style.textColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(style.textColor.copy(alpha = 0.16f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                if (pass.fields?.get("pdfPath") != null) {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = stringResource(R.string.cd_pdf_attached),
                        tint = style.labelColor,
                        modifier = Modifier.size(16.dp)
                    )
                }

                val headerDate = pass.relevantDate?.take(16)?.takeIf { it.isNotBlank() }
                if (headerDate != null && metadata.none { it.second == headerDate }) {
                    Text(
                        text = headerDate,
                        color = style.labelColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }

            PassHeroSection(
                pass = pass,
                typeKey = typeKey,
                textColor = style.textColor,
                labelColor = style.labelColor
            )

            if (metadata.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    metadata.forEachIndexed { index, (label, value) ->
                        val alignment = when {
                            metadata.size == 3 && index == 1 -> Alignment.CenterHorizontally
                            metadata.size > 1 && index == metadata.lastIndex -> Alignment.End
                            else -> Alignment.Start
                        }
                        PassFieldItem(
                            label = label,
                            value = value,
                            textColor = style.textColor,
                            labelColor = style.labelColor,
                            modifier = Modifier.weight(1f),
                            alignment = alignment
                        )
                    }
                }
            }

            if (activeBarcode != null) {
                HorizontalDivider(thickness = 0.5.dp, color = style.textColor.copy(alpha = 0.14f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .clickable { showFullscreenBarcode = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = activeBarcode.asImageBitmap(),
                        contentDescription = stringResource(R.string.action_show_barcode),
                        modifier = if (isSquareBarcode) {
                            Modifier.size(96.dp)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        },
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

@Composable
private fun PassHeroSection(
    pass: PassCard,
    typeKey: String,
    textColor: Color,
    labelColor: Color
) {
    when (typeKey) {
        "boardingpass" -> {
            val origin = pass.field("origin", "departure", "from")
            val destination = pass.field("destination", "arrival", "to")
            if (!origin.isNullOrEmpty() && !destination.isNullOrEmpty()) {
                val originCity = pass.field("originName", "originCity")
                val destCity = pass.field("destinationName", "destinationCity")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = origin.uppercase(),
                            color = textColor,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            maxLines = 1
                        )
                        if (!originCity.isNullOrEmpty()) {
                            Text(
                                text = originCity,
                                color = labelColor,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.Flight,
                        contentDescription = null,
                        tint = labelColor,
                        modifier = Modifier
                            .padding(horizontal = 10.dp)
                            .size(20.dp)
                            .rotate(90f)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = destination.uppercase(),
                            color = textColor,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            textAlign = TextAlign.End,
                            maxLines = 1
                        )
                        if (!destCity.isNullOrEmpty()) {
                            Text(
                                text = destCity,
                                color = labelColor,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
                return
            }
        }
        "giftcard" -> {
            val rawBalance = pass.field("balance")
            if (!rawBalance.isNullOrEmpty()) {
                val currency = pass.field("currencyCode")
                val balanceDisplay = if (!currency.isNullOrEmpty()) "$currency $rawBalance" else rawBalance
                Text(
                    text = balanceDisplay,
                    color = textColor,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                return
            }
        }
        "transit", "transitpass", "transitticket" -> {
            val origin = pass.field("origin")
            val destination = pass.field("destination")
            if (!origin.isNullOrEmpty() && !destination.isNullOrEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = origin,
                        color = textColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = labelColor,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = destination,
                        color = textColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                return
            }
        }
    }

    val heroTitle = pass.logoText?.takeIf { it.isNotBlank() }
        ?: pass.description?.takeIf { it.isNotBlank() }
        ?: defaultPassSubtitle(pass.type)
    Text(
        text = heroTitle,
        color = textColor,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 26.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun collectPassMetadata(pass: PassCard, typeKey: String): List<Pair<String, String>> {
    val items = mutableListOf<Pair<String, String>>()
    fun addIfPresent(label: String, value: String?) {
        val trimmed = value?.trim()
        if (!trimmed.isNullOrEmpty() && items.size < 3) {
            items.add(label to trimmed)
        }
    }

    when (typeKey) {
        "boardingpass" -> {
            val carrier = pass.field("carrierCode", "airline")
            val flight = pass.field("flightNumber", "flight", "flightNo", "flightCode")
            val flightDisplay = listOfNotNull(carrier, flight).joinToString(" ").ifEmpty { null }
            addIfPresent(stringResource(R.string.pass_lbl_flight), flightDisplay)
            addIfPresent(stringResource(R.string.pass_lbl_gate), pass.field("gate", "gateNumber", "gateNo", "boardingGate"))
            addIfPresent(stringResource(R.string.pass_lbl_seat), pass.field("seat", "seatNumber", "seatNo"))
            addIfPresent(stringResource(R.string.pass_lbl_boarding), pass.field("boardingTime", "boarding"))
            addIfPresent(stringResource(R.string.pass_lbl_passenger), pass.field("passengerName", "passenger", "name"))
        }
        "eventticket" -> {
            addIfPresent(stringResource(R.string.pass_lbl_venue), pass.field("venue", "location"))
            addIfPresent(stringResource(R.string.pass_lbl_date_time), pass.relevantDate ?: pass.field("date", "eventDate"))
            val seatParts = listOfNotNull(
                pass.field("section")?.let { "Sec $it" },
                pass.field("row")?.let { "Row $it" },
                pass.field("seat")
            ).joinToString(" • ").ifEmpty { null }
            addIfPresent(stringResource(R.string.pass_lbl_seat), seatParts)
        }
        "giftcard" -> {
            addIfPresent(stringResource(R.string.pass_lbl_card_number), pass.field("cardNumber"))
            addIfPresent(stringResource(R.string.pass_lbl_pin), pass.field("pin"))
        }
        "storecard", "loyaltycard" -> {
            addIfPresent(stringResource(R.string.pass_lbl_member), pass.field("memberName", "accountName"))
            val pointsLabel = pass.field("pointsLabel")?.uppercase() ?: stringResource(R.string.pass_lbl_points)
            addIfPresent(pointsLabel, pass.field("points", "balance"))
            addIfPresent(stringResource(R.string.pass_lbl_tier), pass.field("tier", "level"))
            addIfPresent(stringResource(R.string.pass_lbl_account_id), pass.field("accountId"))
        }
        "transit", "transitpass", "transitticket" -> {
            addIfPresent(stringResource(R.string.pass_lbl_pass_type), pass.field("ticketType"))
            val fare = pass.field("fare")
            if (!fare.isNullOrEmpty()) {
                addIfPresent(stringResource(R.string.pass_lbl_fare), fare)
            } else {
                addIfPresent(stringResource(R.string.pass_lbl_zone), pass.field("zone"))
            }
            addIfPresent(stringResource(R.string.pass_lbl_validity), pass.relevantDate ?: pass.field("validUntil"))
        }
        "coupon", "offer" -> {
            addIfPresent(stringResource(R.string.pass_lbl_promo_code), pass.field("promoCode"))
            addIfPresent(stringResource(R.string.pass_lbl_expires), pass.relevantDate ?: pass.field("expiry", "validUntil"))
        }
        else -> {
            val structured = listOfNotNull(
                pass.field("row1Label")?.let { l -> pass.field("row1Value")?.let { v -> l to v } },
                pass.field("row2Label")?.let { l -> pass.field("row2Value")?.let { v -> l to v } },
                pass.field("row3Label")?.let { l -> pass.field("row3Value")?.let { v -> l to v } }
            )
            if (structured.isNotEmpty()) {
                structured.forEach { (l, v) -> addIfPresent(l.uppercase(), v) }
            } else {
                pass.fields
                    ?.entries
                    ?.filter {
                        it.key !in setOf("pdfPath", "isRedeemed", "logoImagePath", "barcodeEncoding") &&
                            it.value != null &&
                            it.value.toString().isNotBlank()
                    }
                    ?.forEach { addIfPresent(it.key.uppercase(), it.value.toString()) }
            }
        }
    }
    return items
}

@Composable
private fun PassFieldItem(
    label: String,
    value: String,
    textColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    Column(modifier = modifier, horizontalAlignment = alignment) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun FullscreenBarcodeDialog(
    bitmap: Bitmap,
    altText: String?,
    barcodeValue: String,
    isSquare: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val previousBrightness = window?.attributes?.screenBrightness ?: -1f
        if (window != null) {
            window.attributes = window.attributes.apply { screenBrightness = 1.0f }
        }
        onDispose {
            if (window != null) {
                window.attributes = window.attributes.apply { screenBrightness = previousBrightness }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
                .padding(24.dp)
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = Color.Black
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isSquare) 280.dp else 180.dp),
                    contentScale = ContentScale.Fit
                )

                Text(
                    text = altText?.takeIf { it.isNotBlank() } ?: barcodeValue,
                    color = Color.Black,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun isColorLight(color: Color): Boolean {
    val luminance = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    return luminance > 0.5f
}

private fun parseColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrEmpty()) return fallback
    return try {
        val clean = hex.removePrefix("#").removePrefix("0x")
        val colorInt = when (clean.length) {
            6 -> android.graphics.Color.parseColor("#FF$clean")
            8 -> android.graphics.Color.parseColor("#$clean")
            else -> return fallback
        }
        Color(colorInt)
    } catch (_: Exception) {
        fallback
    }
}

private data class PassStyleCache(
    val baseColor: Color,
    val textColor: Color,
    val labelColor: Color,
    val gradient: Brush,
    val borderColor: Color
)
