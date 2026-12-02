package com.example.ui.customer

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GenericStatusBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastEmerald
import com.example.util.CurrencyFormatter

object ShopWishlistPreferences {
    private const val PREFS_NAME = "wifast_shop_wishlist"

    fun loadWishlist(context: Context, uid: String): Set<String> {
        val key = "wishlist_${uid.ifBlank { "guest" }}"
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(key, emptySet())
            .orEmpty()
            .toSet()
    }

    fun toggleWishlist(context: Context, uid: String, productId: String): Set<String> {
        val current = loadWishlist(context, uid).toMutableSet()
        if (productId in current) current.remove(productId) else current.add(productId)
        val key = "wishlist_${uid.ifBlank { "guest" }}"
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(key, current)
            .apply()
        return current
    }
}

fun LazyListScope.trackOrderSectionItems(
    orders: List<ProductOrder>,
    onBrowseCatalog: () -> Unit
) {
    if (orders.isEmpty()) {
        item {
            EmptyStateCard(
                title = "No shipments to track yet",
                subtitle = "Place an order from the Shop Catalog to track real-time dispatch & delivery progress.",
                actionLabel = "Browse Catalog",
                onAction = onBrowseCatalog
            )
        }
        return
    }

    items(orders, key = { "track_${it.id.ifBlank { it.orderCode }}" }) { order ->
        val st = ProductOrderStatus.fromRaw(order.status)
        val tone = when (st) {
            ProductOrderStatus.DELIVERED, ProductOrderStatus.ARRIVED -> BadgeTone.SUCCESS
            ProductOrderStatus.CANCELLED -> BadgeTone.DANGER
            ProductOrderStatus.CONFIRMED, ProductOrderStatus.SHIPPED, ProductOrderStatus.NEAR_LOCATION -> BadgeTone.INFO
            ProductOrderStatus.PENDING -> BadgeTone.WARNING
        }
        val stepIndex = when (st) {
            ProductOrderStatus.PENDING -> 0
            ProductOrderStatus.CONFIRMED -> 1
            ProductOrderStatus.SHIPPED -> 2
            ProductOrderStatus.NEAR_LOCATION -> 3
            ProductOrderStatus.ARRIVED -> 4
            ProductOrderStatus.DELIVERED -> 5
            ProductOrderStatus.CANCELLED -> -1
        }
        val steps = listOf(
            "Order Placed",
            "Confirmed",
            "Out for Delivery",
            "Near Location",
            "Arrived",
            "Delivered"
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = CardDefaults.outlinedCardBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("track_order_card_${order.id}")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    text = "Destination: ${order.deliveryAddress}, ${order.cityArea}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (st != ProductOrderStatus.CANCELLED) {
                    LinearProgressIndicator(
                        progress = { ((stepIndex + 1).coerceIn(1, steps.size)) / steps.size.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        steps.forEachIndexed { idx, label ->
                            val reached = stepIndex >= idx
                            val current = stepIndex == idx
                            Surface(
                                color = when {
                                    current -> MaterialTheme.colorScheme.primary
                                    reached -> WiFastEmerald.copy(alpha = 0.18f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (reached && !current) "✓ $label" else label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        current -> MaterialTheme.colorScheme.onPrimary
                                        reached -> WiFastEmerald
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                if (order.assignedTechnicianName.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalShipping,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Courier Technician: ${order.assignedTechnicianName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (order.deliveryNotes.isNotBlank()) {
                    Text(
                        text = "Latest Tracking Note: ${order.deliveryNotes}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
fun ProductComparisonDialog(
    products: List<ProductItem>,
    onRemove: (ProductItem) -> Unit,
    onSelectBuy: (ProductItem) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("product_comparison_dialog"),
        title = { Text("Compare Parts & Kits (${products.size}/3)") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    products.forEach { product ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.width(210.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = product.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = CurrencyFormatter.formatCentavos(product.priceCentavos),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    color = WiFastEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Category: ${product.category}", style = MaterialTheme.typography.labelSmall)
                                Text("Model: ${product.brandModel.ifBlank { "Standard" }}", style = MaterialTheme.typography.labelSmall)
                                Text("Stock: ${product.stockCount} ${product.unitLabel.ifBlank { "pcs" }}", style = MaterialTheme.typography.labelSmall)
                                Text("Warranty: ${PisoWifiPartnerHelper.STANDARD_WARRANTY_TERMS_TITLE}", style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { onRemove(product) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text("Remove")
                                    }
                                    Button(
                                        onClick = { onSelectBuy(product) },
                                        enabled = product.stockCount > 0L,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text("Buy")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
