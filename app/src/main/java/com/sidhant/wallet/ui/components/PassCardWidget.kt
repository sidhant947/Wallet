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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sidhant.wallet.R
import com.sidhant.wallet.data.PassCard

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
    onClick: () -> Unit
) {
    val (baseColor, isLightBg, textColor, labelColor, gradient, rimBorder) = remember(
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
            parseColor(pass.labelColor, txt.copy(alpha = 0.7f))
        } else {
            txt.copy(alpha = 0.68f)
        }
        PassStyleCache(base, light, txt, lbl, cardSurfaceGradient(base, light), cardSurfaceRimBorder(light))
    }

    val isRedeemed = pass.fields?.get("isRedeemed") == true
    val typeKey = pass.type.lowercase()
    val shape = RoundedCornerShape(24.dp)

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
            isLight = isLightBg,
            modifier = Modifier.matchParentSize()
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isRedeemed) 0.65f else 1f)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (isLightBg) 0.7f else 0.16f))
                        .border(1.dp, textColor.copy(alpha = 0.15f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = passTypeIcon(pass.type),
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pass.organizationName,
                        color = labelColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pass.logoText ?: pass.description ?: defaultPassSubtitle(pass.type),
                        color = textColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!pass.relevantDate.isNullOrEmpty() && typeKey != "boardingpass") {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(textColor.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                tint = labelColor,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = pass.relevantDate.take(16),
                                color = textColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (pass.fields?.get("pdfPath") != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = stringResource(R.string.cd_pdf_attached),
                        tint = labelColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(thickness = 0.5.dp, color = textColor.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(14.dp))

            when (typeKey) {
                "boardingpass" -> BoardingPassBody(pass, textColor, labelColor)
                "eventticket" -> EventTicketBody(pass, textColor, labelColor)
                "giftcard" -> GiftCardBody(pass, textColor, labelColor)
                "storecard", "loyaltycard" -> LoyaltyCardBody(pass, textColor, labelColor)
                "transit", "transitpass", "transitticket" -> TransitPassBody(pass, textColor, labelColor)
                "coupon", "offer" -> OfferPassBody(pass, textColor, labelColor)
                else -> GenericPassBody(pass, textColor, labelColor)
            }
        }

        if (isRedeemed) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.38f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .rotate(-8f)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.5.dp, Color(0xFFEF4444).copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 22.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.badge_redeemed),
                        color = Color(0xFFF87171),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 4.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun BoardingPassBody(pass: PassCard, textColor: Color, labelColor: Color) {
    val origin = pass.field("origin", "departure", "from") ?: "DEP"
    val destination = pass.field("destination", "arrival", "to") ?: "ARR"
    val originCity = listOfNotNull(pass.field("originName", "originCity"), pass.field("originTerminal")?.let { "T$it" }).joinToString(" • ")
    val destinationCity = listOfNotNull(pass.field("destinationName", "destinationCity"), pass.field("destinationTerminal")?.let { "T$it" }).joinToString(" • ")
    val carrier = pass.field("carrierCode", "airline")
    val rawFlight = pass.field("flightNumber", "flight", "flightNo", "flightCode")
    val flightNumber = listOfNotNull(carrier, rawFlight).joinToString(" ").ifEmpty { "—" }
    val gate = pass.field("gate", "gateNumber", "gateNo", "boardingGate") ?: "—"
    val seat = pass.field("seat", "seatNumber", "seatNo") ?: "—"
    val boardingGroup = pass.field("boardingGroup", "group", "zone")
    val boardingTime = pass.field("boardingTime", "boarding") ?: pass.relevantDate
    val passenger = pass.field("passengerName", "passenger", "name")
    val seatClass = pass.field("seatClass", "cabin", "class")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = origin.uppercase(),
                    color = textColor,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
                if (originCity.isNotEmpty()) {
                    Text(
                        text = originCity,
                        color = labelColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(1.dp)
                        .background(labelColor.copy(alpha = 0.5f))
                )
                Icon(
                    imageVector = Icons.Default.Flight,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(22.dp)
                        .rotate(90f)
                )
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(1.dp)
                        .background(labelColor.copy(alpha = 0.5f))
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = destination.uppercase(),
                    color = textColor,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    textAlign = TextAlign.End
                )
                if (destinationCity.isNotEmpty()) {
                    Text(
                        text = destinationCity,
                        color = labelColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PassFieldItem(stringResource(R.string.pass_lbl_flight), flightNumber, textColor, labelColor, Modifier.weight(1f))
            PassFieldItem(stringResource(R.string.pass_lbl_gate), gate, textColor, labelColor, Modifier.weight(1f), Alignment.CenterHorizontally)
            PassFieldItem(stringResource(R.string.pass_lbl_seat), seat, textColor, labelColor, Modifier.weight(1f), Alignment.End)
        }

        if (!passenger.isNullOrEmpty() || !boardingTime.isNullOrEmpty() || !boardingGroup.isNullOrEmpty() || !seatClass.isNullOrEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!passenger.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_passenger), passenger, textColor, labelColor, Modifier.weight(1.2f))
                }
                if (!boardingGroup.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_group), boardingGroup, textColor, labelColor, Modifier.weight(0.8f), if (passenger.isNullOrEmpty()) Alignment.Start else Alignment.CenterHorizontally)
                }
                if (!boardingTime.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_boarding), boardingTime, textColor, labelColor, Modifier.weight(1f), Alignment.End)
                } else if (!seatClass.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_cabin), seatClass, textColor, labelColor, Modifier.weight(1f), Alignment.End)
                }
            }
        }
    }
}

@Composable
private fun EventTicketBody(pass: PassCard, textColor: Color, labelColor: Color) {
    val venue = pass.field("venue", "location") ?: pass.description ?: stringResource(R.string.pass_val_venue)
    val dateTime = pass.relevantDate ?: pass.field("date", "eventDate") ?: stringResource(R.string.pass_val_upcoming)
    val section = pass.field("section") ?: "—"
    val row = pass.field("row") ?: "—"
    val seat = pass.field("seat") ?: "—"
    val ticketType = pass.field("ticketType")
    val gate = pass.field("gate")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PassFieldItem(stringResource(R.string.pass_lbl_venue), venue, textColor, labelColor, Modifier.weight(1.3f))
            PassFieldItem(stringResource(R.string.pass_lbl_date_time), dateTime, textColor, labelColor, Modifier.weight(1f), Alignment.End)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PassFieldItem(stringResource(R.string.pass_lbl_section), section, textColor, labelColor, Modifier.weight(1f))
            PassFieldItem(stringResource(R.string.pass_lbl_row), row, textColor, labelColor, Modifier.weight(1f), Alignment.CenterHorizontally)
            PassFieldItem(stringResource(R.string.pass_lbl_seat), seat, textColor, labelColor, Modifier.weight(1f), Alignment.End)
        }
        if (!ticketType.isNullOrEmpty() || !gate.isNullOrEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!ticketType.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_type), ticketType, textColor, labelColor, Modifier.weight(1f))
                }
                if (!gate.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_gate), gate, textColor, labelColor, Modifier.weight(1f), if (ticketType.isNullOrEmpty()) Alignment.Start else Alignment.End)
                }
            }
        }
    }
}

@Composable
private fun GiftCardBody(pass: PassCard, textColor: Color, labelColor: Color) {
    val rawBalance = pass.field("balance") ?: "—"
    val currency = pass.field("currencyCode")
    val balanceDisplay = if (!currency.isNullOrEmpty() && rawBalance != "—") "$currency $rawBalance" else rawBalance
    val pin = pass.field("pin")
    val cardNumber = pass.field("cardNumber") ?: pass.barcodeAltText ?: pass.barcodeValue

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.pass_lbl_balance),
                color = labelColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = balanceDisplay,
                color = textColor,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End
        ) {
            PassFieldItem(
                label = if (!pin.isNullOrEmpty()) stringResource(R.string.pass_lbl_pin) else stringResource(R.string.pass_lbl_card_number),
                value = pin ?: cardNumber,
                textColor = textColor,
                labelColor = labelColor,
                alignment = Alignment.End
            )
        }
    }
}

@Composable
private fun LoyaltyCardBody(pass: PassCard, textColor: Color, labelColor: Color) {
    val member = pass.field("memberName", "accountName") ?: pass.description ?: stringResource(R.string.pass_val_member)
    val points = pass.field("points", "balance")
    val pointsLabel = pass.field("pointsLabel")?.uppercase() ?: stringResource(R.string.pass_lbl_points)
    val tier = pass.field("tier", "level")
    val accountId = pass.field("accountId") ?: pass.barcodeAltText

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PassFieldItem(stringResource(R.string.pass_lbl_member), member, textColor, labelColor, Modifier.weight(1.2f))
            if (!points.isNullOrEmpty()) {
                PassFieldItem(pointsLabel, points, textColor, labelColor, Modifier.weight(1f), Alignment.End)
            } else if (!tier.isNullOrEmpty()) {
                PassFieldItem(stringResource(R.string.pass_lbl_tier), tier, textColor, labelColor, Modifier.weight(1f), Alignment.End)
            } else if (!accountId.isNullOrEmpty()) {
                PassFieldItem(stringResource(R.string.pass_lbl_account_id), accountId, textColor, labelColor, Modifier.weight(1f), Alignment.End)
            }
        }
        if ((!tier.isNullOrEmpty() && !points.isNullOrEmpty()) || (!accountId.isNullOrEmpty() && (!points.isNullOrEmpty() || !tier.isNullOrEmpty()))) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!tier.isNullOrEmpty() && !points.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_tier), tier, textColor, labelColor, Modifier.weight(1f))
                }
                if (!accountId.isNullOrEmpty() && (!points.isNullOrEmpty() || !tier.isNullOrEmpty())) {
                    PassFieldItem(stringResource(R.string.pass_lbl_account_id), accountId, textColor, labelColor, Modifier.weight(1f), Alignment.End)
                }
            }
        }
    }
}

@Composable
private fun TransitPassBody(pass: PassCard, textColor: Color, labelColor: Color) {
    val origin = pass.field("origin")
    val destination = pass.field("destination")
    val zone = pass.field("zone") ?: stringResource(R.string.pass_val_all_zones)
    val ticketType = pass.field("ticketType") ?: pass.description ?: stringResource(R.string.pass_val_transit_ticket)
    val validUntil = pass.relevantDate ?: pass.field("validUntil") ?: stringResource(R.string.pass_val_active)
    val fare = pass.field("fare")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    imageVector = Icons.Default.DirectionsTransit,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(20.dp)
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
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PassFieldItem(stringResource(R.string.pass_lbl_pass_type), ticketType, textColor, labelColor, Modifier.weight(1.2f))
            PassFieldItem(if (!fare.isNullOrEmpty()) stringResource(R.string.pass_lbl_fare) else stringResource(R.string.pass_lbl_zone), fare ?: zone, textColor, labelColor, Modifier.weight(0.8f), Alignment.CenterHorizontally)
            PassFieldItem(stringResource(R.string.pass_lbl_validity), validUntil, textColor, labelColor, Modifier.weight(1f), Alignment.End)
        }
    }
}

@Composable
private fun OfferPassBody(pass: PassCard, textColor: Color, labelColor: Color) {
    val offerTitle = pass.field("offerTitle", "discount") ?: pass.description ?: stringResource(R.string.pass_val_special_offer)
    val promoCode = pass.field("promoCode") ?: pass.barcodeAltText ?: pass.barcodeValue
    val expires = pass.relevantDate ?: pass.field("expiry", "validUntil") ?: stringResource(R.string.pass_val_limited_time)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = offerTitle,
            color = textColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PassFieldItem(stringResource(R.string.pass_lbl_promo_code), promoCode, textColor, labelColor, Modifier.weight(1f))
            PassFieldItem(stringResource(R.string.pass_lbl_expires), expires, textColor, labelColor, Modifier.weight(1f), Alignment.End)
        }
    }
}

@Composable
private fun GenericPassBody(pass: PassCard, textColor: Color, labelColor: Color) {
    val structuredRows = listOfNotNull(
        pass.field("row1Label")?.let { l -> pass.field("row1Value")?.let { v -> l to v } },
        pass.field("row2Label")?.let { l -> pass.field("row2Value")?.let { v -> l to v } },
        pass.field("row3Label")?.let { l -> pass.field("row3Value")?.let { v -> l to v } }
    )
    val customEntries = if (structuredRows.isNotEmpty()) {
        structuredRows
    } else {
        pass.fields
            ?.entries
            ?.filter {
                it.key !in setOf("pdfPath", "isRedeemed", "header", "subheader") &&
                    it.value != null &&
                    it.value.toString().isNotBlank()
            }
            ?.take(4)
            ?.map { it.key to it.value.toString() }
            ?: emptyList()
    }

    val headerText = pass.field("header")
    val subheaderText = pass.field("subheader")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!headerText.isNullOrEmpty() || !subheaderText.isNullOrEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (!headerText.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_header), headerText, textColor, labelColor, Modifier.weight(1f))
                }
                if (!subheaderText.isNullOrEmpty()) {
                    PassFieldItem(stringResource(R.string.pass_lbl_subheader), subheaderText, textColor, labelColor, Modifier.weight(1f), if (headerText.isNullOrEmpty()) Alignment.Start else Alignment.End)
                }
            }
        }
        if (customEntries.isNotEmpty()) {
            customEntries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val first = pair[0]
                    PassFieldItem(
                        first.first.uppercase(),
                        first.second,
                        textColor,
                        labelColor,
                        Modifier.weight(1f)
                    )
                    if (pair.size > 1) {
                        val second = pair[1]
                        PassFieldItem(
                            second.first.uppercase(),
                            second.second,
                            textColor,
                            labelColor,
                            Modifier.weight(1f),
                            Alignment.End
                        )
                    }
                }
            }
        } else if (headerText.isNullOrEmpty() && subheaderText.isNullOrEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PassFieldItem(
                    stringResource(R.string.pass_lbl_details),
                    pass.description ?: stringResource(R.string.pass_val_wallet_pass),
                    textColor,
                    labelColor,
                    Modifier.weight(1.3f)
                )
                if (!pass.relevantDate.isNullOrEmpty()) {
                    PassFieldItem(
                        stringResource(R.string.pass_lbl_date),
                        pass.relevantDate,
                        textColor,
                        labelColor,
                        Modifier.weight(1f),
                        Alignment.End
                    )
                }
            }
        }
    }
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
            letterSpacing = 0.7.sp,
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

fun isColorLight(color: Color): Boolean {
    val luminance = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    return luminance > 0.5f
}

fun parseColor(hex: String?, fallback: Color): Color {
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
    val isLight: Boolean,
    val textColor: Color,
    val labelColor: Color,
    val gradient: androidx.compose.ui.graphics.Brush,
    val rimBorder: androidx.compose.ui.graphics.Brush
)
