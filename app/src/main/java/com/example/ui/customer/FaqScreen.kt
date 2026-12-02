package com.example.ui.customer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.EmptyStateCard

data class FaqEntry(
    val id: String,
    val topic: String,
    val question: String,
    val answer: String,
    val relatedCategory: String? = null
)

object WiFastFaqCatalog {
    val CATEGORIES = listOf(
        "All",
        "PisoWiFi",
        "Hardware",
        "Billing"
    )

    val TOPICS = listOf(
        "All",
        "Booking & Quotes",
        "Invoices & Payment",
        "Troubleshooting",
        "Accounts & Safety"
    )

    fun classifyCategory(entry: FaqEntry): String {
        val hay = "${entry.topic} ${entry.question} ${entry.answer} ${entry.relatedCategory.orEmpty()}".lowercase()
        if (Regex("(pay|gcash|price|cost|quote|quotation|billing|invoice|commission|payout|fee|refund|estimator)").containsMatchIn(hay)) {
            return "Billing"
        }
        if (Regex("(pisowifi|vendo|coinslot|portal|mikrotik|voucher|sub-vendo|orange pi)").containsMatchIn(hay)) {
            return "PisoWiFi"
        }
        return "Hardware"
    }

    val ITEMS = listOf(
        FaqEntry(
            id = "booking_cost_estimator",
            topic = "Booking & Quotes",
            question = "How do I book a repair and check estimated service costs?",
            answer = "Open New Request or tap Cost Estimator to choose your device type and issue. You will see standard PH labor, parts, and travel ranges upfront before submitting your booking and selecting a repair date and time slot."
        ),
        FaqEntry(
            id = "invoice_extra_parts",
            topic = "Invoices & Payment",
            question = "How does the Customer Invoice work if extra replacement parts are needed?",
            answer = "Once an approved quotation is active, your Customer Invoice (#INV-...) appears inside the Job Order Request. If the technician discovers an additional damaged component during repair, they can update the replacement parts description and amount on your invoice so your total amount to pay stays transparent."
        ),
        FaqEntry(
            id = "payment_verification",
            topic = "Invoices & Payment",
            question = "What payment methods are accepted and how are receipts verified?",
            answer = "WiFast Repair Hub supports Cash, GCash, and Bank Transfer. Tap Pay Invoice or Record Payment inside your Job Order Request, enter the amount and reference number (plus an optional receipt photo), and an administrator will verify your payment."
        ),
        FaqEntry(
            id = "reschedule_cancel",
            topic = "Booking & Quotes",
            question = "Can a repair schedule be updated or cancelled?",
            answer = "Pending and open requests can be cancelled from the Job Order Request screen. If you need to reschedule your time slot, contact your assigned technician using the Call or Text icon buttons in the job order so they can update the schedule and remarks."
        ),
        FaqEntry(
            id = "pisowifi_troubleshooting",
            topic = "Troubleshooting",
            question = "PisoWiFi: Captive portal not loading, stuck on boot, or rejecting coins?",
            answer = "First check that the 12V/5V power supply indicator is steady and the LAN cable to your ISP modem or access point is firmly seated. Avoid unplugging the Orange Pi while active to prevent SD card corruption; if the coinslot continues rejecting valid coins or the portal stays offline, book a Pisowifi Repair.",
            relatedCategory = "Pisowifi Repair"
        ),
        FaqEntry(
            id = "tubig_machine_troubleshooting",
            topic = "Troubleshooting",
            question = "Tubig Machine: Accepts coins but does not dispense water?",
            answer = "Confirm that the main water supply valve is open, the tank is not empty, and the coinslot power switch is on. A weak humming noise with no flow usually points to a clogged check valve, failed solenoid, or 12V diaphragm pump—book a Tubig Machine Repair for safe replacement.",
            relatedCategory = "Tubig Machine Repair"
        ),
        FaqEntry(
            id = "cellphone_troubleshooting",
            topic = "Troubleshooting",
            question = "Cellphone: Cracked LCD, fast battery drain, or loose charging port?",
            answer = "Before booking, inspect the USB-C/Lightning port for lint and test with another known-good charger and cable. If the screen shows lines/black spots or the battery is swollen, power the phone off immediately and request a Cellphone Repair.",
            relatedCategory = "Cellphone Repair"
        ),
        FaqEntry(
            id = "aircon_troubleshooting",
            topic = "Troubleshooting",
            question = "Aircon: Unit blows warm air, drips water indoors, or shows blinking lights?",
            answer = "Clean the removable front dust filters and confirm the thermostat is set to Cool mode (18°C–23°C). Indoor dripping is commonly caused by a clogged drain line, while warm airflow or blinking timer LEDs indicate capacitor, thermistor, or refrigerant issues—book an Aircon Repair.",
            relatedCategory = "Aircon Repair"
        ),
        FaqEntry(
            id = "computer_electronics_troubleshooting",
            topic = "Troubleshooting",
            question = "Computer & Electronics: PC powers on with no display, or CCTV camera offline?",
            answer = "For desktops/laptops, disconnect external USB hubs and check monitor cables; for CCTV/printers, confirm the 12V PSU adapter LED is lit. Avoid opening high-voltage power boards yourself—book a Computer Repair or Electronics Repair for safe diagnostics.",
            relatedCategory = "Computer Repair"
        ),
        FaqEntry(
            id = "new_installation_scope",
            topic = "Booking & Quotes",
            question = "What is included in a New Installation job order?",
            answer = "New Installation covers site survey, router or PisoWiFi unboxing and portal setup, outdoor AP mounting, Cat6 LAN cabling/RJ45 termination, and post-setup speed and coin/voucher verification.",
            relatedCategory = "New Installation"
        ),
        FaqEntry(
            id = "verified_tech_contact",
            topic = "Accounts & Safety",
            question = "How are technicians verified and how do we communicate during a job?",
            answer = "Every technician submits government ID credentials for administrator review before appearing in Verified Techs. Once a technician accepts your job order, your contact details unlock for them with direct Call and Text icon buttons inside the job order, alongside live GPS map tracking."
        )
    )
}

@Composable
fun FaqScreen(
    onBookRepair: (String) -> Unit,
    onOpenEstimator: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedTopic by remember { mutableStateOf("All") }
    var expandedIds by remember { mutableStateOf(setOf(WiFastFaqCatalog.ITEMS.first().id)) }

    val filteredItems = remember(searchQuery, selectedCategory, selectedTopic) {
        val q = searchQuery.trim().lowercase()
        WiFastFaqCatalog.ITEMS.filter { entry ->
            val entryCategory = WiFastFaqCatalog.classifyCategory(entry)
            val matchesCategory = selectedCategory == "All" || entryCategory.equals(selectedCategory, ignoreCase = true)
            val matchesTopic = selectedTopic == "All" || entry.topic == selectedTopic
            val matchesQuery = q.isEmpty() ||
                entry.question.lowercase().contains(q) ||
                entry.answer.lowercase().contains(q) ||
                entry.topic.lowercase().contains(q) ||
                entryCategory.lowercase().contains(q) ||
                (entry.relatedCategory?.lowercase()?.contains(q) == true)
            matchesCategory && matchesTopic && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("faq_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                ),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Frequently Asked Questions",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "WiFast Help & FAQ",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Quick answers on repairs, troubleshooting, invoices, and verified technicians.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenEstimator,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("faq_open_estimator_button")
                        ) {
                            Icon(Icons.Filled.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cost Estimator")
                        }
                        Button(
                            onClick = { onBookRepair("Pisowifi Repair") },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("faq_book_repair_button")
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Book Repair")
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search PisoWiFi, Tubig machine, invoice, aircon, cellphone...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear FAQ search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("faq_search_input")
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WiFastFaqCatalog.CATEGORIES.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category) },
                            leadingIcon = if (selectedCategory == category) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier.testTag("faq_category_$category")
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WiFastFaqCatalog.TOPICS.forEach { topic ->
                        FilterChip(
                            selected = selectedTopic == topic,
                            onClick = { selectedTopic = topic },
                            label = { Text(topic) },
                            modifier = Modifier.testTag("faq_topic_$topic")
                        )
                    }
                }
            }
        }

        if (filteredItems.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No matching FAQ answers",
                    subtitle = "Try another keyword or reset the category/topic filters to browse all answers.",
                    actionLabel = "Show All FAQs",
                    onAction = {
                        searchQuery = ""
                        selectedCategory = "All"
                        selectedTopic = "All"
                    }
                )
            }
        } else {
            items(filteredItems, key = { it.id }) { entry ->
                val isExpanded = entry.id in expandedIds
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedIds = if (isExpanded) expandedIds - entry.id else expandedIds + entry.id
                        }
                        .testTag("faq_item_${entry.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = WiFastFaqCatalog.classifyCategory(entry),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = entry.topic,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = entry.question,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse answer" else "Expand answer",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                Text(
                                    text = entry.answer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!entry.relatedCategory.isNullOrBlank()) {
                                    FilledTonalButton(
                                        onClick = { onBookRepair(entry.relatedCategory) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("faq_book_cat_${entry.id}")
                                    ) {
                                        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Book ${entry.relatedCategory}")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
