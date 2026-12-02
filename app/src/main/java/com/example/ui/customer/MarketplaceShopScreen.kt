package com.example.ui.customer

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastEmerald
import com.example.util.CurrencyFormatter
import com.example.util.DeliveryFeeCalculator

@Composable
fun CustomerProductMarketplaceScreen(
    products: List<ProductItem>,
    orders: List<ProductOrder>,
    defaultPhone: String,
    defaultCity: String,
    defaultAddress: String,
    platformSettings: PlatformSettings,
    isBusy: Boolean,
    onPlaceOrder: (
        product: ProductItem,
        contactPhone: String,
        deliveryAddress: String,
        cityArea: String,
        quantity: Long,
        paymentMethod: String,
        paymentReference: String,
        notes: String
    ) -> Unit,
    onCancelOrder: (ProductOrder) -> Unit,
    modifier: Modifier = Modifier,
    onPlaceOrderWithReferral: ((
        product: ProductItem,
        contactPhone: String,
        deliveryAddress: String,
        cityArea: String,
        quantity: Long,
        paymentMethod: String,
        paymentReference: String,
        notes: String,
        referralCodeInput: String
    ) -> Unit)? = null,
    onRateDeliveryTech: (ProductOrder, Int, String) -> Unit = { _, _, _ -> },
    defaultReferralCode: String = "",
    onPlaceOrderDetailed: ((
        product: ProductItem,
        contactPhone: String,
        deliveryAddress: String,
        cityArea: String,
        quantity: Long,
        paymentMethod: String,
        paymentReference: String,
        notes: String,
        referralCodeInput: String,
        distanceKm: Long
    ) -> Unit)? = null,
    banners: List<MarketplaceBanner> = emptyList(),
    currentUserId: String = "",
    productReviews: List<ProductReview> = emptyList(),
    onSubmitProductReview: (productId: String, orderId: String, rating: Int, comment: String) -> Unit = { _, _, _, _ -> }
) {
    val context = LocalContext.current
    var subTab by remember { mutableIntStateOf(0) } // 0=Catalog, 1=My Orders, 2=Track Order
    var showDeliveredOrdersHistory by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var wishlistOnly by remember { mutableStateOf(false) }
    var wishlistIds by remember(currentUserId) {
        mutableStateOf(ShopWishlistPreferences.loadWishlist(context, currentUserId))
    }
    var compareProductIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var showCompareDialog by remember { mutableStateOf(false) }
    var detailTarget by remember { mutableStateOf<ProductItem?>(null) }
    var orderTarget by remember { mutableStateOf<ProductItem?>(null) }
    var rateDeliveryOrder by remember { mutableStateOf<ProductOrder?>(null) }

    val activeBanners = remember(banners) {
        banners.filter { it.active }.sortedBy { it.sortOrder }
    }

    val activeCustomerOrders = remember(orders) {
        orders.filter {
            it.status !in listOf(ProductOrderStatus.DELIVERED.name, ProductOrderStatus.CANCELLED.name)
        }
    }
    val deliveredCustomerOrders = remember(orders) {
        orders.filter {
            it.status in listOf(ProductOrderStatus.DELIVERED.name, ProductOrderStatus.CANCELLED.name)
        }
    }

    val activeCatalog = remember(products) { products.filter { it.active } }
    val categoryChips = remember(activeCatalog) {
        val extras = activeCatalog.map { it.category }.filter { it.isNotBlank() && it !in ProductCategories.ALL }.distinct()
        listOf("All") + ProductCategories.ALL + extras
    }
    val filteredProducts = remember(activeCatalog, searchQuery, selectedCategory, wishlistOnly, wishlistIds) {
        val q = searchQuery.trim().lowercase()
        activeCatalog.filter { item ->
            val matchesWishlist = !wishlistOnly || item.id in wishlistIds
            val matchesCat = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.brandModel.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                item.category.lowercase().contains(q)
            matchesWishlist && matchesCat && matchesQuery
        }
    }
    val comparedProducts = remember(activeCatalog, compareProductIds) {
        compareProductIds.mapNotNull { cid -> activeCatalog.firstOrNull { it.id == cid } }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("customer_marketplace_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                shape = MaterialTheme.shapes.large
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Storefront,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "WiFast Parts & Tech Shop",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Order genuine PisoWiFi kits, coinslots, routers, Tubig machine parts & accessories.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = subTab == 0,
                            onClick = { subTab = 0 },
                            label = { Text("Shop Catalog (${activeCatalog.size})") },
                            modifier = Modifier.testTag("shop_subtab_catalog")
                        )
                        FilterChip(
                            selected = subTab == 1,
                            onClick = { subTab = 1 },
                            label = { Text("My Orders (${orders.size})") },
                            modifier = Modifier.testTag("shop_subtab_orders")
                        )
                        FilterChip(
                            selected = subTab == 2,
                            onClick = { subTab = 2 },
                            label = { Text("Track Order (${activeCustomerOrders.size})") },
                            modifier = Modifier.testTag("shop_subtab_track_order")
                        )
                    }
                }
            }
        }

        if (subTab == 0) {
            if (activeBanners.isNotEmpty()) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("marketplace_banners_carousel")
                    ) {
                        items(activeBanners, key = { it.id.ifBlank { it.title } }) { banner ->
                            val hasLink = banner.linkUrl.isNotBlank()
                            Card(
                                onClick = {
                                    if (hasLink) {
                                        val normalizedUrl = AffiliateCodeHelper.normalizeBrowserUrl(banner.linkUrl, banner.linkUrl)
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl)))
                                        }.onFailure {
                                            Toast.makeText(context, "Unable to open banner link.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .widthIn(min = 260.dp, max = 310.dp)
                                    .testTag("marketplace_banner_card_${banner.id}")
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (banner.imageBase64.isNotBlank()) {
                                        Base64ImagePreview(
                                            base64Data = banner.imageBase64,
                                            contentDescription = banner.title,
                                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(120.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            GenericStatusBadge(
                                                label = banner.badgeText.ifBlank { "PROMO" },
                                                tone = BadgeTone.INFO
                                            )
                                            if (hasLink) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = "Open promo link",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = banner.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (banner.subtitle.isNotBlank()) {
                                            Text(
                                                text = banner.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (hasLink) {
                                            Text(
                                                text = "Tap to open link",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search PisoWiFi kit, coinslot, Mikrotik, parts...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shop_search_input")
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = wishlistOnly,
                        onClick = { wishlistOnly = !wishlistOnly },
                        label = { Text("Wishlist (${wishlistIds.size})") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (wishlistOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("shop_filter_wishlist")
                    )
                    categoryChips.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) },
                            modifier = Modifier.testTag("shop_filter_$cat")
                        )
                    }
                }
            }
            if (comparedProducts.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth().testTag("shop_compare_dock")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Compare (${comparedProducts.size}/3)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { compareProductIds = emptyList() }) {
                                    Text("Clear")
                                }
                                Button(
                                    onClick = { showCompareDialog = true },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("shop_open_compare_button")
                                ) {
                                    Text("Compare Now")
                                }
                            }
                        }
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No marketplace products available",
                        subtitle = if (activeCatalog.isEmpty()) {
                            "Operations Managers and Administrators can add WiFast kits and replacement parts here."
                        } else {
                            "Try clearing your search or selecting 'All' categories."
                        },
                        actionLabel = if (selectedCategory != "All" || searchQuery.isNotBlank()) "Show All" else null,
                        onAction = if (selectedCategory != "All" || searchQuery.isNotBlank()) {
                            {
                                selectedCategory = "All"
                                searchQuery = ""
                            }
                        } else null
                    )
                }
            } else {
                items(filteredProducts, key = { it.id.ifBlank { it.name } }) { product ->
                    val inStock = product.stockCount > 0L
                    val isWishlisted = product.id in wishlistIds
                    val isCompared = product.id in compareProductIds
                    val itemReviews = remember(productReviews, product.id) {
                        productReviews.filter { it.productId == product.id }
                    }
                    val avgRating = if (itemReviews.isNotEmpty()) itemReviews.map { it.rating }.average() else 0.0
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { detailTarget = product }
                            .testTag("shop_product_card_${product.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (product.imageBase64.isNotBlank()) {
                                    Base64ImagePreview(
                                        base64Data = product.imageBase64,
                                        contentDescription = product.name,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                } else {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(84.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Inventory2,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = product.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                wishlistIds = ShopWishlistPreferences.toggleWishlist(context, currentUserId, product.id)
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("wishlist_toggle_${product.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (isWishlisted) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                                contentDescription = if (isWishlisted) "Remove from wishlist" else "Save to wishlist",
                                                tint = if (isWishlisted) com.example.ui.theme.WiFastRose else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = listOfNotNull(
                                            product.category.takeIf { it.isNotBlank() },
                                            product.brandModel.takeIf { it.isNotBlank() }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${CurrencyFormatter.formatCentavos(product.priceCentavos)} / ${product.unitLabel.ifBlank { "piece" }}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                            color = WiFastEmerald,
                                            fontWeight = FontWeight.Bold
                                        )
                                        GenericStatusBadge(
                                            label = if (inStock) "In Stock: ${product.stockCount}" else "Out of Stock",
                                            tone = if (inStock) BadgeTone.SUCCESS else BadgeTone.DANGER
                                        )
                                    }
                                    if (itemReviews.isNotEmpty()) {
                                        Text(
                                            text = "★ ${String.format(java.util.Locale.US, "%.1f", avgRating)} (${itemReviews.size} verified review${if (itemReviews.size == 1) "" else "s"})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = WiFastAmber
                                        )
                                    }
                                }
                            }
                            if (product.description.isNotBlank()) {
                                Text(
                                    text = product.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        compareProductIds = if (isCompared) {
                                            compareProductIds - product.id
                                        } else {
                                            (compareProductIds + product.id).takeLast(3)
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("compare_toggle_${product.id}")
                                ) {
                                    Text(if (isCompared) "Compared ✓" else "Compare")
                                }
                                Button(
                                    onClick = { detailTarget = product },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("buy_product_button_${product.id}")
                                ) {
                                    Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (inStock) "View Details & Buy" else "Out of Stock")
                                }
                            }
                        }
                    }
                }
            }
        } else if (subTab == 2) {
            trackOrderSectionItems(
                orders = orders,
                onBrowseCatalog = { subTab = 0 }
            )
        } else {
            if (orders.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No product orders yet",
                        subtitle = "Order PisoWiFi parts or accessories from the Shop Catalog.",
                        actionLabel = "Browse Catalog",
                        onAction = { subTab = 0 }
                    )
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showDeliveredOrdersHistory,
                            onClick = { showDeliveredOrdersHistory = false },
                            label = { Text("Active Orders (${activeCustomerOrders.size})") },
                            modifier = Modifier.testTag("cust_orders_active_filter")
                        )
                        FilterChip(
                            selected = showDeliveredOrdersHistory,
                            onClick = { showDeliveredOrdersHistory = true },
                            label = { Text("Delivered History (${deliveredCustomerOrders.size})") },
                            modifier = Modifier.testTag("cust_orders_history_filter")
                        )
                    }
                }
                val displayedOrders = if (showDeliveredOrdersHistory) deliveredCustomerOrders else activeCustomerOrders
                if (displayedOrders.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = if (showDeliveredOrdersHistory) "No delivered orders in history yet" else "No active product orders",
                            subtitle = if (showDeliveredOrdersHistory) {
                                "Completed deliveries move here so you can rate your delivery Technician."
                            } else {
                                "Browse the Shop Catalog to place a new order."
                            }
                        )
                    }
                } else {
                    items(displayedOrders, key = { it.id.ifBlank { it.orderCode } }) { order ->
                        val st = ProductOrderStatus.fromRaw(order.status)
                        val tone = when (st) {
                            ProductOrderStatus.DELIVERED, ProductOrderStatus.ARRIVED -> BadgeTone.SUCCESS
                            ProductOrderStatus.CANCELLED -> BadgeTone.DANGER
                            ProductOrderStatus.CONFIRMED, ProductOrderStatus.SHIPPED, ProductOrderStatus.NEAR_LOCATION -> BadgeTone.INFO
                            ProductOrderStatus.PENDING -> BadgeTone.WARNING
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = CardDefaults.outlinedCardBorder(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("customer_order_card_${order.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = order.orderCode,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    GenericStatusBadge(label = st.label, tone = tone)
                                }
                                Text(
                                    text = "${order.productName} × ${order.quantity}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Total: ${CurrencyFormatter.formatCentavos(order.totalCentavos)} • ${order.paymentMethod}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                    color = WiFastEmerald
                                )
                                if (order.deliveryFeeCentavos > 0L || order.distanceKm > 0L) {
                                    Text(
                                        text = "Delivery Fee (${order.distanceKm} km): ${CurrencyFormatter.formatCentavos(order.deliveryFeeCentavos)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (order.discountCentavos > 0L) {
                                    Text(
                                        text = "Discount: -${CurrencyFormatter.formatCentavos(order.discountCentavos)}" +
                                            if (order.discountReason.isNotBlank()) " (${order.discountReason})" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WiFastAmber
                                    )
                                }
                                Text(
                                    text = "Deliver to: ${order.deliveryAddress}, ${order.cityArea} (${order.contactPhone})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (st != ProductOrderStatus.CANCELLED) {
                                    val milestoneIdx = when (st) {
                                        ProductOrderStatus.PENDING -> 0
                                        ProductOrderStatus.CONFIRMED -> 1
                                        ProductOrderStatus.SHIPPED -> 2
                                        ProductOrderStatus.NEAR_LOCATION -> 3
                                        ProductOrderStatus.ARRIVED -> 4
                                        ProductOrderStatus.DELIVERED -> 5
                                        ProductOrderStatus.CANCELLED -> -1
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("cust_order_milestone_${order.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            listOf(
                                                1 to "Confirmed",
                                                2 to "On the Way",
                                                3 to "Near Location",
                                                4 to "Arrived",
                                                5 to "Delivered"
                                            ).forEach { (stepNum, stepLabel) ->
                                                val reached = milestoneIdx >= stepNum
                                                val isCurrent = milestoneIdx == stepNum
                                                Surface(
                                                    color = when {
                                                        isCurrent -> MaterialTheme.colorScheme.primary
                                                        reached -> WiFastEmerald.copy(alpha = 0.2f)
                                                        else -> MaterialTheme.colorScheme.surface
                                                    },
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(
                                                        text = if (reached && !isCurrent) "✓ $stepLabel" else stepLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                                                        else if (reached) WiFastEmerald
                                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (order.assignedTechnicianName.isNotBlank()) {
                                    Text(
                                        text = "Delivery Technician: ${order.assignedTechnicianName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (order.deliveryNotes.isNotBlank()) {
                                    Text("Delivery Update: ${order.deliveryNotes}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (order.notes.isNotBlank()) {
                                    Text("Notes: ${order.notes}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (st == ProductOrderStatus.PENDING) {
                                    OutlinedButton(
                                        onClick = { onCancelOrder(order) },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("cancel_product_order_${order.id}")
                                    ) {
                                        Text("Cancel Order", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                if (st == ProductOrderStatus.DELIVERED && order.assignedTechnicianId.isNotBlank()) {
                                    if (!order.hasTechReview) {
                                        Button(
                                            onClick = { rateDeliveryOrder = order },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("rate_delivery_tech_${order.id}")
                                        ) {
                                            Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Rate Delivery Tech")
                                        }
                                    } else if (order.techRating > 0L) {
                                        Text(
                                            text = "Your Rating: ${order.techRating} / 5 ★" +
                                                if (order.techReviewComment.isNotBlank()) " — \"${order.techReviewComment}\"" else "",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = WiFastEmerald,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCompareDialog && comparedProducts.isNotEmpty()) {
        ProductComparisonDialog(
            products = comparedProducts,
            onRemove = { p ->
                compareProductIds = compareProductIds - p.id
                if (compareProductIds.isEmpty()) showCompareDialog = false
            },
            onSelectBuy = { p ->
                showCompareDialog = false
                orderTarget = p
            },
            onDismiss = { showCompareDialog = false }
        )
    }

    val productToPreview = detailTarget
    if (productToPreview != null) {
        val verifiedOrder = orders.firstOrNull {
            it.productId == productToPreview.id &&
                it.status != ProductOrderStatus.CANCELLED.name
        }
        val reviewsForProduct = productReviews.filter { it.productId == productToPreview.id }
        ProductDetailPopupDialog(
            product = productToPreview,
            isBusy = isBusy,
            onDismiss = { detailTarget = null },
            onProceedToBuy = {
                detailTarget = null
                orderTarget = productToPreview
            },
            isWishlisted = productToPreview.id in wishlistIds,
            onToggleWishlist = {
                wishlistIds = ShopWishlistPreferences.toggleWishlist(context, currentUserId, productToPreview.id)
            },
            reviews = reviewsForProduct,
            verifiedOrderIdForReview = verifiedOrder?.id,
            onSubmitReview = { rating, comment ->
                val oid = verifiedOrder?.id
                if (!oid.isNullOrBlank()) {
                    onSubmitProductReview(productToPreview.id, oid, rating, comment)
                }
            }
        )
    }

    val productToOrder = orderTarget
    if (productToOrder != null) {
        PlaceProductOrderDialog(
            product = productToOrder,
            defaultPhone = defaultPhone,
            defaultCity = defaultCity,
            defaultAddress = defaultAddress,
            platformSettings = platformSettings,
            onDismiss = { orderTarget = null },
            onSubmit = { phone, addr, city, qty, method, ref, notes ->
                onPlaceOrder(productToOrder, phone, addr, city, qty, method, ref, notes)
                orderTarget = null
                subTab = 1
            },
            onSubmitWithReferral = if (onPlaceOrderWithReferral != null) {
                { phone, addr, city, qty, method, ref, notes, referralCode ->
                    onPlaceOrderWithReferral(productToOrder, phone, addr, city, qty, method, ref, notes, referralCode)
                    orderTarget = null
                    subTab = 1
                }
            } else null,
            defaultReferralCode = defaultReferralCode,
            onSubmitDetailed = if (onPlaceOrderDetailed != null) {
                { phone, addr, city, qty, method, ref, notes, referralCode, distanceKm ->
                    onPlaceOrderDetailed(
                        productToOrder,
                        phone,
                        addr,
                        city,
                        qty,
                        method,
                        ref,
                        notes,
                        referralCode,
                        distanceKm
                    )
                    orderTarget = null
                    subTab = 1
                }
            } else null
        )
    }

    val orderToRate = rateDeliveryOrder
    if (orderToRate != null) {
        var rating by remember(orderToRate.id) { mutableIntStateOf(5) }
        var comment by remember(orderToRate.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rateDeliveryOrder = null },
            modifier = Modifier.testTag("rate_delivery_dialog"),
            title = { Text("Rate Delivery by ${orderToRate.assignedTechnicianName.ifBlank { "Technician" }}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Rate delivery speed and service for ${orderToRate.orderCode} (${orderToRate.productName}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { rating = star },
                                modifier = Modifier.testTag("delivery_rate_star_$star")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = "$star stars",
                                    tint = if (star <= rating) com.example.ui.theme.WiFastAmber else MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Delivery Review Comment") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delivery_rate_comment_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRateDeliveryTech(orderToRate, rating, comment.trim())
                        rateDeliveryOrder = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("submit_delivery_review_button")
                ) {
                    Text("Submit Rating")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { rateDeliveryOrder = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun ProductDetailPopupDialog(
    product: ProductItem,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onProceedToBuy: () -> Unit,
    isWishlisted: Boolean = false,
    onToggleWishlist: (() -> Unit)? = null,
    reviews: List<ProductReview> = emptyList(),
    verifiedOrderIdForReview: String? = null,
    onSubmitReview: ((rating: Int, comment: String) -> Unit)? = null
) {
    val inStock = product.stockCount > 0L
    var reviewRating by remember(product.id) { mutableIntStateOf(5) }
    var reviewComment by remember(product.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("product_detail_popup_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (product.category.isNotBlank() || product.brandModel.isNotBlank()) {
                        Text(
                            text = listOfNotNull(
                                product.category.takeIf { it.isNotBlank() },
                                product.brandModel.takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (onToggleWishlist != null) {
                    IconButton(
                        onClick = onToggleWishlist,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isWishlisted) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Toggle wishlist",
                            tint = if (isWishlisted) com.example.ui.theme.WiFastRose else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (product.imageBase64.isNotBlank()) {
                    Base64ImagePreview(
                        base64Data = product.imageBase64,
                        contentDescription = product.name,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Inventory2,
                                contentDescription = product.name,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${CurrencyFormatter.formatCentavos(product.priceCentavos)} / ${product.unitLabel.ifBlank { "piece" }}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                        color = WiFastEmerald,
                        fontWeight = FontWeight.Bold
                    )
                    GenericStatusBadge(
                        label = if (inStock) "In Stock: ${product.stockCount}" else "Out of Stock",
                        tone = if (inStock) BadgeTone.SUCCESS else BadgeTone.DANGER
                    )
                }
                GenericStatusBadge(
                    label = PisoWifiPartnerHelper.STANDARD_WARRANTY_TERMS_TITLE,
                    tone = BadgeTone.INFO
                )
                if (product.sellerName.isNotBlank()) {
                    Text(
                        text = "Sold by: ${product.sellerName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Text(
                    text = "Product Description & Specifications",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = product.description.ifBlank { "Genuine WiFast hardware & replacement parts verified for quality and compatibility." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Text(
                    text = "Verified Buyer Reviews (${reviews.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (reviews.isEmpty()) {
                    Text(
                        text = "No verified reviews yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    reviews.take(5).forEach { rev ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${rev.customerName} • ${"★".repeat(rev.rating.toInt().coerceIn(1, 5))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = rev.comment,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                if (!verifiedOrderIdForReview.isNullOrBlank() && onSubmitReview != null) {
                    Text(
                        text = "Leave a Verified Review",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { reviewRating = star },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = "$star stars",
                                    tint = if (star <= reviewRating) WiFastAmber else MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = reviewComment,
                        onValueChange = { reviewComment = it },
                        label = { Text("Share your review") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            if (reviewComment.trim().isNotEmpty()) {
                                onSubmitReview(reviewRating, reviewComment.trim())
                                reviewComment = ""
                            }
                        },
                        enabled = !isBusy && reviewComment.trim().isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Publish Verified Review")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onProceedToBuy,
                enabled = !isBusy && inStock,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("proceed_to_buy_button")
            ) {
                Icon(Icons.Filled.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (inStock) "Proceed to Buy" else "Out of Stock")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun PlaceProductOrderDialog(
    product: ProductItem,
    defaultPhone: String,
    defaultCity: String,
    defaultAddress: String,
    platformSettings: PlatformSettings,
    onDismiss: () -> Unit,
    onSubmit: (
        contactPhone: String,
        deliveryAddress: String,
        cityArea: String,
        quantity: Long,
        paymentMethod: String,
        paymentReference: String,
        notes: String
    ) -> Unit,
    onSubmitWithReferral: ((
        contactPhone: String,
        deliveryAddress: String,
        cityArea: String,
        quantity: Long,
        paymentMethod: String,
        paymentReference: String,
        notes: String,
        referralCodeInput: String
    ) -> Unit)? = null,
    defaultReferralCode: String = "",
    onSubmitDetailed: ((
        contactPhone: String,
        deliveryAddress: String,
        cityArea: String,
        quantity: Long,
        paymentMethod: String,
        paymentReference: String,
        notes: String,
        referralCodeInput: String,
        distanceKm: Long
    ) -> Unit)? = null
) {
    val maxQty = product.stockCount.coerceAtLeast(1L)
    var quantity by remember(product.id) { mutableLongStateOf(1L) }
    var contactPhone by remember(defaultPhone) { mutableStateOf(defaultPhone) }
    var cityArea by remember(defaultCity) { mutableStateOf(defaultCity) }
    var deliveryAddress by remember(defaultAddress) { mutableStateOf(defaultAddress) }
    var distanceKmInput by remember(product.id) { mutableStateOf("0") }
    val paymentMethods = remember(platformSettings) {
        listOf("Cash on Delivery", "GCash", "Bank Transfer")
    }
    var paymentMethod by remember { mutableStateOf(paymentMethods.first()) }
    var paymentReference by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var referralCodeInput by remember(product.id, defaultReferralCode) { mutableStateOf(defaultReferralCode) }

    val distanceKm = distanceKmInput.trim().toLongOrNull()?.coerceIn(0L, 500L) ?: 0L
    val subtotalCentavos = product.priceCentavos * quantity
    val deliveryFeeCentavos = DeliveryFeeCalculator.calculateFeeCentavos(
        distanceKm = distanceKm,
        baseFeeCentavos = platformSettings.deliveryBaseFeeCentavos,
        perKmFeeCentavos = platformSettings.deliveryPerKmFeeCentavos
    )
    val totalCentavos = DeliveryFeeCalculator.calculateOrderTotalCentavos(
        unitPriceCentavos = product.priceCentavos,
        quantity = quantity,
        deliveryFeeCentavos = deliveryFeeCentavos,
        discountCentavos = 0L
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("place_product_order_dialog"),
        title = { Text("Order ${product.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${CurrencyFormatter.formatCentavos(product.priceCentavos)} each • Stock: ${product.stockCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quantity", style = MaterialTheme.typography.titleSmall)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { if (quantity > 1L) quantity-- },
                            enabled = quantity > 1L,
                            modifier = Modifier.testTag("order_qty_minus")
                        ) {
                            Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "Decrease quantity")
                        }
                        Text(
                            text = quantity.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("order_qty_value")
                        )
                        IconButton(
                            onClick = { if (quantity < maxQty) quantity++ },
                            enabled = quantity < maxQty,
                            modifier = Modifier.testTag("order_qty_plus")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = "Increase quantity")
                        }
                    }
                }
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = { contactPhone = it },
                    label = { Text("Mobile Contact Number *") },
                    placeholder = { Text("0917 123 4567") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    trailingIcon = {
                        ContactPhonePickerButton(
                            onPhonePicked = { contactPhone = it },
                            testTag = "order_pick_contact_button"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("order_phone_input")
                )
                OutlinedTextField(
                    value = cityArea,
                    onValueChange = { cityArea = it },
                    label = { Text("City / Municipality *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("order_city_input")
                )
                OutlinedTextField(
                    value = deliveryAddress,
                    onValueChange = { deliveryAddress = it },
                    label = { Text("Complete Delivery Address *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("order_address_input")
                )
                OutlinedTextField(
                    value = distanceKmInput,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() } && raw.length <= 4) {
                            distanceKmInput = raw
                        }
                    },
                    label = { Text("Estimated Distance from Hub (km)") },
                    supportingText = {
                        Text(
                            "Delivery rate: ${CurrencyFormatter.formatCentavos(platformSettings.deliveryBaseFeeCentavos)} base + ${CurrencyFormatter.formatCentavos(platformSettings.deliveryPerKmFeeCentavos)}/km"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("order_distance_km_input")
                )
                Text("Payment Method", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    paymentMethods.forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            label = { Text(method) }
                        )
                    }
                }
                if (paymentMethod == "GCash" && platformSettings.gcashMerchantNumber.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Send GCash to ${platformSettings.gcashMerchantName} (${platformSettings.gcashMerchantNumber})",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                if (paymentMethod != "Cash on Delivery") {
                    OutlinedTextField(
                        value = paymentReference,
                        onValueChange = { paymentReference = it },
                        label = { Text("Payment Reference #") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Order Notes (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = referralCodeInput,
                    onValueChange = { referralCodeInput = it },
                    label = { Text("Affiliate / Referral ID (Optional)") },
                    placeholder = { Text("e.g., WF123456 or invite link") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("order_referral_input")
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Items Subtotal", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = CurrencyFormatter.formatCentavos(subtotalCentavos),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Delivery Fee ($distanceKm km)", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = CurrencyFormatter.formatCentavos(deliveryFeeCentavos),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                modifier = Modifier.testTag("order_delivery_fee_text")
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Total to Pay", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = CurrencyFormatter.formatCentavos(totalCentavos),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("order_total_text")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        onSubmitDetailed != null -> onSubmitDetailed(
                            contactPhone.trim(),
                            deliveryAddress.trim(),
                            cityArea.trim(),
                            quantity,
                            paymentMethod,
                            paymentReference.trim(),
                            notes.trim(),
                            referralCodeInput.trim(),
                            distanceKm
                        )
                        onSubmitWithReferral != null -> onSubmitWithReferral(
                            contactPhone.trim(),
                            deliveryAddress.trim(),
                            cityArea.trim(),
                            quantity,
                            paymentMethod,
                            paymentReference.trim(),
                            notes.trim(),
                            referralCodeInput.trim()
                        )
                        else -> onSubmit(
                            contactPhone.trim(),
                            deliveryAddress.trim(),
                            cityArea.trim(),
                            quantity,
                            paymentMethod,
                            paymentReference.trim(),
                            notes.trim()
                        )
                    }
                },
                enabled = contactPhone.trim().length >= 5 &&
                    cityArea.trim().length >= 2 &&
                    deliveryAddress.trim().length >= 4,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_place_order_button")
            ) {
                Text("Place Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
