package com.sidhant.wallet.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sidhant.wallet.R
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.data.IdentityCard
import com.sidhant.wallet.data.PassCard
import com.sidhant.wallet.data.WalletCard
import com.sidhant.wallet.ui.components.GlassCard
import com.sidhant.wallet.ui.components.IdentityCardWidget
import com.sidhant.wallet.ui.components.PassCardWidget
import com.sidhant.wallet.ui.theme.AccentAmber
import com.sidhant.wallet.ui.theme.DarkBackground
import com.sidhant.wallet.ui.theme.DarkBorder
import com.sidhant.wallet.ui.theme.DarkCardSurface
import com.sidhant.wallet.ui.theme.DarkElevatedSurface
import com.sidhant.wallet.ui.theme.ErrorRed
import com.sidhant.wallet.ui.theme.LightBorder
import com.sidhant.wallet.ui.theme.LightElevatedSurface
import com.sidhant.wallet.ui.theme.LightSurface
import com.sidhant.wallet.ui.theme.LightTextPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    wallets: List<WalletCard>,
    passes: List<PassCard>,
    identities: List<IdentityCard>,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onAddCard: (Int) -> Unit,
    onWalletClick: (WalletCard) -> Unit,
    onPassClick: (PassCard) -> Unit,
    onIdentityClick: (IdentityCard) -> Unit,
    onEditWallet: (WalletCard) -> Unit,
    onDeleteWallet: (Long) -> Unit,
    onEditPass: (PassCard) -> Unit,
    onDeletePass: (Long) -> Unit,
    onEditIdentity: (IdentityCard) -> Unit,
    onDeleteIdentity: (Long) -> Unit,
    onReorderWallets: (List<Long>) -> Unit,
    onReorderPasses: (List<Long>) -> Unit,
    onReorderIdentities: (List<Long>) -> Unit,
    onOpenSettings: () -> Unit,
    crypto: CryptoManager? = null,
    showPassBarcode: Boolean = false,
    paymentCardsOnly: Boolean = false
) {
    val effectiveTab = if (paymentCardsOnly) 0 else selectedTab
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedNetworkFilter by remember { mutableStateOf("all") }
    var selectedPassFilter by remember { mutableStateOf("all") }
    var isTimelineSort by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val isDark = MaterialTheme.colorScheme.background == DarkBackground
    val paymentsListState = rememberLazyListState()
    val passesListState = rememberLazyListState()
    val identitiesListState = rememberLazyListState()
    val actionBg = if (isDark) DarkElevatedSurface else LightElevatedSurface
    val actionTint = if (isDark) Color.White else LightTextPrimary

    pendingDelete?.let { (label, onConfirm) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            title = { Text(stringResource(R.string.delete_dialog_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.delete_confirm_message, label)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onConfirm()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRed)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sidhant947/Wallet"))
                                context.startActivity(intent)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = stringResource(R.string.cd_github),
                                tint = AccentAmber,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                },
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(actionBg),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = stringResource(R.string.cd_settings),
                                tint = actionTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onAddCard(effectiveTab) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add))
            }
        },
        bottomBar = {
            if (!paymentCardsOnly) {
                Column {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = if (isDark) DarkBorder else LightBorder
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = effectiveTab == 0,
                            onClick = { onTabSelected(0) },
                            icon = {
                                Icon(
                                    imageVector = if (effectiveTab == 0) Icons.Filled.CreditCard else Icons.Outlined.CreditCard,
                                    contentDescription = stringResource(R.string.tab_payments)
                                )
                            },
                            label = { Text(stringResource(R.string.tab_payments)) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        )
                        NavigationBarItem(
                            selected = effectiveTab == 1,
                            onClick = { onTabSelected(1) },
                            icon = {
                                Icon(
                                    imageVector = if (effectiveTab == 1) Icons.Filled.ConfirmationNumber else Icons.Outlined.ConfirmationNumber,
                                    contentDescription = stringResource(R.string.tab_passes)
                                )
                            },
                            label = { Text(stringResource(R.string.tab_passes)) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        )
                        NavigationBarItem(
                            selected = effectiveTab == 2,
                            onClick = { onTabSelected(2) },
                            icon = {
                                Icon(
                                    imageVector = if (effectiveTab == 2) Icons.Filled.Badge else Icons.Outlined.Badge,
                                    contentDescription = stringResource(R.string.tab_identity)
                                )
                            },
                            label = { Text(stringResource(R.string.tab_identity)) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (effectiveTab) {
                0 -> {
                    val networks = listOf("all", "visa", "mastercard", "rupay", "amex", "discover", "unionpay")
                    val availableNetworks = remember(wallets) {
                        networks.filter { net ->
                            net == "all" || wallets.any { it.network?.equals(net, ignoreCase = true) == true }
                        }
                    }
                    LaunchedEffect(availableNetworks) {
                        if (selectedNetworkFilter !in availableNetworks) {
                            selectedNetworkFilter = "all"
                        }
                    }
                    val filteredWallets = remember(wallets, searchQuery, selectedNetworkFilter) {
                        wallets.filter { w ->
                            val matchesQuery = searchQuery.isEmpty() ||
                                    w.name.contains(searchQuery, ignoreCase = true) ||
                                    w.number.contains(searchQuery, ignoreCase = true) ||
                                    (w.issuer?.contains(searchQuery, ignoreCase = true) == true) ||
                                    (w.network?.contains(searchQuery, ignoreCase = true) == true)

                            val matchesFilter = selectedNetworkFilter == "all" ||
                                    w.network?.equals(selectedNetworkFilter, ignoreCase = true) == true

                            matchesQuery && matchesFilter
                        }
                    }

                    ReorderableCardList(
                        items = filteredWallets,
                        keyOf = { it.id ?: it.hashCode().toLong() },
                        listState = paymentsListState,
                        canReorder = searchQuery.isEmpty() && selectedNetworkFilter == "all",
                        onReorder = { reordered ->
                            onReorderWallets(reordered.mapNotNull { it.id })
                        },
                        contentPadding = PaddingValues(bottom = 80.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        headerContent = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SearchBarBox(
                                    query = searchQuery,
                                    onQueryChange = { searchQuery = it },
                                    hint = stringResource(R.string.search_cards_hint),
                                    isDark = isDark,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                )

                                if (availableNetworks.size > 1) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        for (net in availableNetworks) {
                                            FilterSegmentChip(
                                                label = if (net == "all") stringResource(R.string.filter_all) else net.uppercase(),
                                                isSelected = selectedNetworkFilter == net,
                                                onClick = { selectedNetworkFilter = net },
                                                isDark = isDark
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                            }
                        },
                        emptyContent = {
                            EmptyStateView(
                                icon = Icons.Outlined.CreditCard,
                                message = if (wallets.isEmpty()) stringResource(R.string.empty_cards) else stringResource(R.string.empty_cards_search),
                                isDark = isDark
                            )
                        }
                    ) { card ->
                        SwipeableCardContainer(
                            onEdit = { onEditWallet(card) },
                            onDelete = {
                                card.id?.let { id ->
                                    pendingDelete = card.name to { onDeleteWallet(id) }
                                }
                            }
                        ) {
                            GlassCard(
                                card = card,
                                maskNumber = true,
                                onClick = { onWalletClick(card) }
                            )
                        }
                    }
                }
                1 -> {
                    val passCategories = listOf("all", "storeCard", "giftCard", "coupon", "eventTicket", "boardingPass", "transit", "generic")
                    val matchesPassCategory: (PassCard, String) -> Boolean = { p, cat ->
                        cat == "all" ||
                            p.type.equals(cat, ignoreCase = true) ||
                            (cat == "storeCard" && p.type.equals("loyaltyCard", ignoreCase = true)) ||
                            (cat == "coupon" && p.type.equals("offer", ignoreCase = true)) ||
                            (cat == "transit" && (p.type.equals("transitPass", ignoreCase = true) || p.type.equals("transitTicket", ignoreCase = true)))
                    }
                    val availablePassCategories = remember(passes) {
                        passCategories.filter { cat ->
                            cat == "all" || passes.any { matchesPassCategory(it, cat) }
                        }
                    }
                    LaunchedEffect(availablePassCategories) {
                        if (selectedPassFilter !in availablePassCategories) {
                            selectedPassFilter = "all"
                        }
                    }
                    val sortedPasses = remember(passes, searchQuery, selectedPassFilter, isTimelineSort) {
                        val filtered = passes.filter { p ->
                            val matchesQuery = searchQuery.isEmpty() ||
                                    p.organizationName.contains(searchQuery, ignoreCase = true) ||
                                    p.barcodeValue.contains(searchQuery, ignoreCase = true) ||
                                    (p.description?.contains(searchQuery, ignoreCase = true) == true)

                            matchesQuery && matchesPassCategory(p, selectedPassFilter)
                        }

                        if (isTimelineSort) {
                            filtered.sortedWith { a, b ->
                                val dateA = a.relevantDate
                                val dateB = b.relevantDate
                                when {
                                    dateA == null && dateB == null -> 0
                                    dateA == null -> 1
                                    dateB == null -> -1
                                    else -> dateA.compareTo(dateB)
                                }
                            }
                        } else {
                            filtered
                        }
                    }

                    ReorderableCardList(
                        items = sortedPasses,
                        keyOf = { it.id ?: it.hashCode().toLong() },
                        listState = passesListState,
                        canReorder = searchQuery.isEmpty() && selectedPassFilter == "all" && !isTimelineSort,
                        onReorder = { reordered ->
                            onReorderPasses(reordered.mapNotNull { it.id })
                        },
                        contentPadding = PaddingValues(bottom = 80.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        headerContent = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SearchBarBox(
                                        query = searchQuery,
                                        onQueryChange = { searchQuery = it },
                                        hint = stringResource(R.string.search_passes_hint),
                                        isDark = isDark,
                                        modifier = Modifier.weight(1f)
                                    )

                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (isTimelineSort) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                                else if (isDark) DarkCardSurface else LightSurface
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = if (isTimelineSort) MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
                                                else if (isDark) DarkBorder else LightBorder,
                                                shape = RoundedCornerShape(14.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        IconButton(onClick = { isTimelineSort = !isTimelineSort }) {
                                            Icon(
                                                imageVector = Icons.Default.Timeline,
                                                contentDescription = stringResource(R.string.cd_timeline),
                                                tint = if (isTimelineSort) MaterialTheme.colorScheme.primary
                                                else if (isDark) Color.White.copy(alpha = 0.70f) else Color.Black.copy(alpha = 0.54f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                if (availablePassCategories.size > 1) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        for (cat in availablePassCategories) {
                                            val label = when (cat) {
                                                "all" -> stringResource(R.string.filter_all)
                                                "storeCard" -> stringResource(R.string.pass_cat_loyalty)
                                                "giftCard" -> stringResource(R.string.pass_cat_gift_card)
                                                "coupon" -> stringResource(R.string.pass_cat_offer)
                                                "eventTicket" -> stringResource(R.string.pass_cat_event_ticket)
                                                "boardingPass" -> stringResource(R.string.pass_cat_boarding_pass)
                                                "transit" -> stringResource(R.string.pass_cat_transit)
                                                else -> stringResource(R.string.pass_cat_generic)
                                            }
                                            FilterSegmentChip(
                                                label = label,
                                                isSelected = selectedPassFilter == cat,
                                                onClick = { selectedPassFilter = cat },
                                                isDark = isDark
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        },
                        emptyContent = {
                            EmptyStateView(
                                icon = Icons.Outlined.ConfirmationNumber,
                                message = if (passes.isEmpty()) stringResource(R.string.empty_passes) else stringResource(R.string.empty_passes_search),
                                isDark = isDark
                            )
                        }
                    ) { pass ->
                        SwipeableCardContainer(
                            onEdit = { onEditPass(pass) },
                            onDelete = {
                                pass.id?.let { id ->
                                    pendingDelete = pass.organizationName to { onDeletePass(id) }
                                }
                            }
                        ) {
                            PassCardWidget(
                                pass = pass,
                                showBarcode = showPassBarcode,
                                crypto = crypto,
                                onClick = { onPassClick(pass) }
                            )
                        }
                    }
                }
                2 -> {
                    val filteredIdentities = remember(identities, searchQuery) {
                        identities.filter { id ->
                            searchQuery.isEmpty() ||
                                    id.name.contains(searchQuery, ignoreCase = true) ||
                                    id.value.contains(searchQuery, ignoreCase = true) ||
                                    id.cardType.contains(searchQuery, ignoreCase = true)
                        }
                    }

                    ReorderableCardList(
                        items = filteredIdentities,
                        keyOf = { it.id ?: it.hashCode().toLong() },
                        listState = identitiesListState,
                        canReorder = searchQuery.isEmpty(),
                        onReorder = { reordered ->
                            onReorderIdentities(reordered.mapNotNull { it.id })
                        },
                        contentPadding = PaddingValues(bottom = 80.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        headerContent = {
                            SearchBarBox(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                hint = stringResource(R.string.search_identities_hint),
                                isDark = isDark,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        },
                        emptyContent = {
                            EmptyStateView(
                                icon = Icons.Outlined.Badge,
                                message = if (identities.isEmpty()) stringResource(R.string.empty_identities) else stringResource(R.string.empty_identities_search),
                                isDark = isDark
                            )
                        }
                    ) { idCard ->
                        SwipeableCardContainer(
                            onEdit = { onEditIdentity(idCard) },
                            onDelete = {
                                idCard.id?.let { id ->
                                    pendingDelete = idCard.name to { onDeleteIdentity(id) }
                                }
                            }
                        ) {
                            IdentityCardWidget(
                                identity = idCard,
                                onClick = { onIdentityClick(idCard) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> ReorderableCardList(
    items: List<T>,
    keyOf: (T) -> Long,
    listState: LazyListState = rememberLazyListState(),
    canReorder: Boolean,
    onReorder: (List<T>) -> Unit,
    contentPadding: PaddingValues,
    verticalArrangement: Arrangement.Vertical,
    headerContent: (@Composable () -> Unit)? = null,
    emptyContent: (@Composable () -> Unit)? = null,
    itemContent: @Composable (T) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var localItems by remember(items) { mutableStateOf(items) }
    var draggingKey by remember { mutableStateOf<Long?>(null) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement
    ) {
        if (headerContent != null) {
            item(key = "header") {
                headerContent()
            }
        }
        if (localItems.isEmpty() && emptyContent != null) {
            item(key = "empty") {
                Box(modifier = Modifier.fillParentMaxHeight(0.7f)) {
                    emptyContent()
                }
            }
        } else {
            items(localItems, key = { keyOf(it) }) { item ->
                val key = keyOf(item)
                val isDragging = draggingKey == key
                val scale by animateFloatAsState(
                    targetValue = if (isDragging) 1.02f else 1f,
                    label = "dragScale"
                )

                Box(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .then(if (isDragging) Modifier else Modifier.animateItem())
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        if (isDragging) {
                            translationY = draggingOffsetY
                        }
                        scaleX = scale
                        scaleY = scale
                    }
                    .pointerInput(key, canReorder) {
                        if (!canReorder) return@pointerInput
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingKey = key
                                draggingOffsetY = 0f
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                draggingOffsetY += dragAmount.y
                                val visible = listState.layoutInfo.visibleItemsInfo
                                val currentInfo = visible.firstOrNull { it.key == key } ?: return@detectDragGesturesAfterLongPress
                                val currentIndex = localItems.indexOfFirst { keyOf(it) == key }
                                if (currentIndex == -1) return@detectDragGesturesAfterLongPress

                                val currentCenter = currentInfo.offset + draggingOffsetY + currentInfo.size / 2f
                                val nextInfo = visible.firstOrNull { it.index == currentInfo.index + 1 }
                                val prevInfo = visible.firstOrNull { it.index == currentInfo.index - 1 }

                                if (nextInfo != null && currentCenter > nextInfo.offset + nextInfo.size / 2f && currentIndex + 1 < localItems.size) {
                                    val mutable = localItems.toMutableList()
                                    val moved = mutable.removeAt(currentIndex)
                                    mutable.add(currentIndex + 1, moved)
                                    localItems = mutable
                                    draggingOffsetY -= (nextInfo.offset - currentInfo.offset)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (prevInfo != null && currentCenter < prevInfo.offset + prevInfo.size / 2f && currentIndex - 1 >= 0) {
                                    val mutable = localItems.toMutableList()
                                    val moved = mutable.removeAt(currentIndex)
                                    mutable.add(currentIndex - 1, moved)
                                    localItems = mutable
                                    draggingOffsetY += (currentInfo.offset - prevInfo.offset)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                draggingKey = null
                                draggingOffsetY = 0f
                                onReorder(localItems)
                            },
                            onDragCancel = {
                                draggingKey = null
                                draggingOffsetY = 0f
                                localItems = items
                            }
                        )
                    }
            ) {
                itemContent(item)
            }
        }
        }
    }
}

@Composable
private fun SwipeableCardContainer(
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentOnEdit by rememberUpdatedState(onEdit)
    val currentOnDelete by rememberUpdatedState(onDelete)
    var gestureHandled by remember { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (!gestureHandled && value != SwipeToDismissBoxValue.Settled) {
                gestureHandled = true
                when (value) {
                    SwipeToDismissBoxValue.StartToEnd -> currentOnDelete()
                    SwipeToDismissBoxValue.EndToStart -> currentOnEdit()
                    SwipeToDismissBoxValue.Settled -> {}
                }
            }
            false
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.28f }
    )

    LaunchedEffect(dismissState.targetValue, dismissState.currentValue) {
        if (dismissState.targetValue == SwipeToDismissBoxValue.Settled &&
            dismissState.currentValue == SwipeToDismissBoxValue.Settled
        ) {
            gestureHandled = false
        }
        if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val direction = dismissState.dismissDirection

            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = ErrorRed,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = ErrorRed,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    val editTint = MaterialTheme.colorScheme.onBackground
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.action_edit),
                                color = editTint,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.action_edit),
                                tint = editTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                SwipeToDismissBoxValue.Settled -> {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
    ) {
        content()
    }
}

@Composable
fun SearchBarBox(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isDark) DarkCardSurface else LightSurface)
            .border(
                width = 1.dp,
                color = if (isDark) DarkBorder else LightBorder,
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(
                    text = hint,
                    style = TextStyle(
                        color = if (isDark) Color.White.copy(alpha = 0.38f) else Color.Black.copy(alpha = 0.38f),
                        fontSize = 14.sp
                    )
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = stringResource(R.string.cd_clear),
                            tint = if (isDark) Color.White.copy(alpha = 0.54f) else Color.Black.copy(alpha = 0.45f)
                        )
                    }
                }
            },
            singleLine = true,
            textStyle = TextStyle(
                color = if (isDark) Color.White else Color.Black,
                fontSize = 14.sp
            ),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun FilterSegmentChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    isDark: Boolean
) {
    val bg = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        if (isDark) DarkElevatedSurface else LightSurface
    }
    val textColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (isSelected) {
        Color.Transparent
    } else {
        if (isDark) DarkBorder else LightBorder
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            letterSpacing = 0.6.sp
        )
    }
}

@Composable
fun EmptyStateView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
    isDark: Boolean
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = if (isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.26f)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = message,
                textAlign = TextAlign.Center,
                fontSize = 14.sp,
                color = if (isDark) Color.White.copy(alpha = 0.54f) else Color.Black.copy(alpha = 0.45f),
                fontWeight = FontWeight.Normal,
                lineHeight = 20.sp
            )
        }
    }
}
