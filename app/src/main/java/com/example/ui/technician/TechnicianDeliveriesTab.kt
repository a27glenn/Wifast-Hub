package com.example.ui.technician

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ProductOrder
import com.example.model.ProductOrderStatus
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GenericStatusBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastEmerald
import com.example.util.CurrencyFormatter

@Composable
fun TechnicianDeliveriesTab(
    deliveries: List<ProductOrder>,
    isBusy: Boolean,
    onUpdateDeliveryStatus: (ProductOrder, ProductOrderStatus, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var subTab by remember { mutableIntStateOf(0) } // 0=Active Deliveries, 1=Delivered History
    var deliveryToComplete by remember { mutableStateOf<ProductOrder?>(null) }

    val activeDeliveries = remember(deliveries) {
        deliveries.filter {
            it.status !in listOf(ProductOrderStatus.DELIVERED.name, ProductOrderStatus.CANCELLED.name)
        }
    }
    val deliveredHistory = remember(deliveries) {
        deliveries.filter { it.status == ProductOrderStatus.DELIVERED.name }
    }
    val displayed = if (subTab == 0) activeDeliveries else deliveredHistory

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tech_deliveries_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Product Deliveries",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Orders assigned to you by Managers appear here. Once marked Delivered, orders move out to Delivered History for customer rating.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = subTab == 0,
                            onClick = { subTab = 0 },
                            label = { Text("Active Deliveries (${activeDeliveries.size})") },
                            modifier = Modifier.testTag("tech_deliveries_active_tab")
                        )
                        FilterChip(
                            selected = subTab == 1,
                            onClick = { subTab = 1 },
                            label = { Text("Delivered History (${deliveredHistory.size})") },
                            modifier = Modifier.testTag("tech_deliveries_history_tab")
                        )
                    }
                }
            }
        }

        if (displayed.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (subTab == 0) "No active product deliveries" else "No delivered products yet",
                    subtitle = if (subTab == 0) {
                        "When a Manager assigns a customer product order for you to deliver, it will appear here."
                    } else {
                        "Orders you mark as Delivered move here with customer feedback ratings."
                    }
                )
            }
        } else {
            items(displayed, key = { it.id.ifBlank { it.orderCode } }) { order ->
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
                        .testTag("tech_delivery_card_${order.id}")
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
                            text = "${order.productName} × ${order.quantity} — ${CurrencyFormatter.formatCentavos(order.totalCentavos)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Customer: ${order.customerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Deliver to: ${order.deliveryAddress}, ${order.cityArea}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Payment: ${order.paymentMethod}" + if (order.paymentReference.isNotBlank()) " • Ref: ${order.paymentReference}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (order.deliveryFeeCentavos > 0L || order.distanceKm > 0L) {
                                    Text(
                                        text = "Delivery Fee (${order.distanceKm} km): ${CurrencyFormatter.formatCentavos(order.deliveryFeeCentavos)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (order.discountCentavos > 0L) {
                                    Text(
                                        text = "Discount: -${CurrencyFormatter.formatCentavos(order.discountCentavos)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WiFastAmber
                                    )
                                }
                            }
                            if (order.contactPhone.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${order.contactPhone.trim()}")))
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("tech_delivery_call_${order.id}")
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = "Call ${order.customerName}")
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${order.contactPhone.trim()}")))
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("tech_delivery_sms_${order.id}")
                                    ) {
                                        Icon(Icons.Filled.Sms, contentDescription = "Text ${order.customerName}")
                                    }
                                }
                            }
                        }

                        if (order.notes.isNotBlank()) {
                            Text("Order Notes: ${order.notes}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (order.deliveryNotes.isNotBlank()) {
                            Text(
                                text = "Delivery Remarks: ${order.deliveryNotes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (subTab == 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (st == ProductOrderStatus.PENDING || st == ProductOrderStatus.CONFIRMED) {
                                    FilledTonalButton(
                                        onClick = {
                                            onUpdateDeliveryStatus(
                                                order,
                                                ProductOrderStatus.SHIPPED,
                                                "Technician picked up item and is on the way."
                                            )
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("tech_delivery_ship_${order.id}")
                                    ) {
                                        Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("On the Way")
                                    }
                                }
                                if (st == ProductOrderStatus.CONFIRMED || st == ProductOrderStatus.SHIPPED) {
                                    FilledTonalButton(
                                        onClick = {
                                            onUpdateDeliveryStatus(
                                                order,
                                                ProductOrderStatus.NEAR_LOCATION,
                                                "Technician is near your delivery location."
                                            )
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("tech_delivery_near_${order.id}")
                                    ) {
                                        Icon(Icons.Filled.NearMe, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Near Location")
                                    }
                                }
                                if (st == ProductOrderStatus.CONFIRMED ||
                                    st == ProductOrderStatus.SHIPPED ||
                                    st == ProductOrderStatus.NEAR_LOCATION
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            onUpdateDeliveryStatus(
                                                order,
                                                ProductOrderStatus.ARRIVED,
                                                "Technician has arrived at delivery location."
                                            )
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("tech_delivery_arrived_${order.id}")
                                    ) {
                                        Icon(Icons.Filled.WhereToVote, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Arrived")
                                    }
                                }
                                if (st in listOf(
                                        ProductOrderStatus.CONFIRMED,
                                        ProductOrderStatus.SHIPPED,
                                        ProductOrderStatus.NEAR_LOCATION,
                                        ProductOrderStatus.ARRIVED
                                    )
                                ) {
                                    Button(
                                        onClick = { deliveryToComplete = order },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("tech_delivery_complete_${order.id}")
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Mark Delivered")
                                    }
                                }
                            }
                        } else {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            Text(
                                text = "Delivered: ${CurrencyFormatter.formatDate(order.deliveredAt ?: order.updatedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (order.hasTechReview && order.techRating > 0L) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.Star, contentDescription = null, tint = WiFastAmber, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Customer Rating: ${order.techRating} / 5" +
                                            if (order.techReviewComment.isNotBlank()) " — \"${order.techReviewComment}\"" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = WiFastEmerald
                                    )
                                }
                            } else {
                                Text(
                                    text = "Awaiting customer delivery rating",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val targetOrder = deliveryToComplete
    if (targetOrder != null) {
        var note by remember(targetOrder.id) { mutableStateOf("Delivered in good condition and received by customer.") }
        AlertDialog(
            onDismissRequest = { deliveryToComplete = null },
            modifier = Modifier.testTag("confirm_delivery_dialog"),
            title = { Text("Complete Delivery ${targetOrder.orderCode}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${targetOrder.productName} × ${targetOrder.quantity} for ${targetOrder.customerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Delivery Handover Note") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_delivery_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDeliveryStatus(targetOrder, ProductOrderStatus.DELIVERED, note.trim())
                        deliveryToComplete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_mark_delivered_button")
                ) {
                    Text("Confirm Delivered")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deliveryToComplete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
