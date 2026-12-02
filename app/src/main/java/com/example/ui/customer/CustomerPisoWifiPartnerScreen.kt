package com.example.ui.customer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastEmerald
import com.example.util.CurrencyFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerPisoWifiPartnerScreen(
    myPartner: PisoWifiPartner?,
    salesLogs: List<PartnerSalesLog>,
    payouts: List<PartnerPayout>,
    defaultCity: String,
    isBusy: Boolean,
    onApply: (
        cityArea: String,
        machineCount: Long,
        machineSerials: List<String>,
        requestedSharePercent: Double,
        machineCostCentavos: Long,
        acceptAgreement: Boolean
    ) -> Unit,
    onAcceptAgreement: (String) -> Unit,
    onRegisterMachineQr: (PisoWifiPartner, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Application form state
    var applyCity by remember(defaultCity) { mutableStateOf(defaultCity) }
    var applyMachines by remember { mutableStateOf("1") }
    var applySerials by remember { mutableStateOf("") }
    var applyShare by remember { mutableStateOf("60") }
    var applyCostPesos by remember { mutableStateOf("18000") }
    var acceptTerms by remember { mutableStateOf(true) }

    // QR generator state
    var qrMachineSerial by remember(myPartner) {
        mutableStateOf(
            myPartner?.machineSerials?.firstOrNull().orEmpty().ifBlank {
                "${myPartner?.partnerCode ?: "WFP"}-M01"
            }
        )
    }
    var qrMaintenanceType by remember { mutableStateOf("PREVENTIVE_MAINTENANCE") }
    var qrTypeExpanded by remember { mutableStateOf(false) }
    var generatedQrPayload by remember(myPartner) {
        val partnerCode = myPartner?.partnerCode.orEmpty().ifBlank { "WFP-PARTNER" }
        val serial = myPartner?.machineSerials?.firstOrNull().orEmpty().ifBlank { "PW-UNIT-01" }
        mutableStateOf(
            PisoWifiPartnerHelper.buildMaintenanceQrPayload(
                partnerCode = partnerCode,
                machineSerial = serial,
                maintenanceType = "PREVENTIVE_MAINTENANCE",
                cityArea = myPartner?.cityArea ?: defaultCity
            )
        )
    }

    // ROI Calculator state
    var roiCostInput by remember(myPartner) {
        mutableStateOf(
            ((myPartner?.machineCostCentavos ?: 18000_00L) / 100.0).toInt().toString()
        )
    }
    var roiMonthlySalesInput by remember { mutableStateOf("9000") }
    var roiShareInput by remember(myPartner) {
        mutableStateOf((myPartner?.sharePercent ?: 60.0).toInt().toString())
    }
    val roiResult = remember(roiCostInput, roiMonthlySalesInput, roiShareInput) {
        PisoWifiPartnerHelper.computeRoiBreakEven(
            machineCostPesos = roiCostInput.toDoubleOrNull() ?: 18000.0,
            monthlyGrossSalesPesos = roiMonthlySalesInput.toDoubleOrNull() ?: 9000.0,
            sharePercent = roiShareInput.toDoubleOrNull() ?: 60.0
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("customer_partner_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ),
                shape = MaterialTheme.shapes.large
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Router,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PisoWiFi Partner Hub",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Track vending revenue share, calculate ROI, and generate downloadable PNG maintenance QR stickers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (myPartner == null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.testTag("partner_application_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Join PisoWiFi Partner Network",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Submit your PisoWiFi site application for Manager approval and unlock maintenance QR stickers & revenue payouts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = applyCity,
                            onValueChange = { applyCity = it },
                            label = { Text("Site City / Barangay *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("partner_apply_city_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = applyMachines,
                                onValueChange = { applyMachines = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Units") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("partner_apply_units_input")
                            )
                            OutlinedTextField(
                                value = applyShare,
                                onValueChange = { applyShare = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Share % (max 60%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("partner_apply_share_input")
                            )
                        }
                        OutlinedTextField(
                            value = applySerials,
                            onValueChange = { applySerials = it },
                            label = { Text("Machine Serials (comma-separated, optional)") },
                            placeholder = { Text("e.g., PW-QC-01, PW-QC-02") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = applyCostPesos,
                            onValueChange = { applyCostPesos = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Machine Investment (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = PisoWifiPartnerHelper.PARTNER_AGREEMENT_TEXT,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = acceptTerms,
                                onCheckedChange = { acceptTerms = it }
                            )
                            Text(
                                text = "I agree to the WiFast PisoWiFi Partners Agreement (v1.0)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Button(
                            onClick = {
                                val serialList = applySerials.split(",")
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                val costPesos = applyCostPesos.toDoubleOrNull() ?: 18000.0
                                onApply(
                                    applyCity,
                                    (applyMachines.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                                    serialList,
                                    (applyShare.toDoubleOrNull() ?: 60.0).coerceIn(10.0, 60.0),
                                    (costPesos * 100).toLong(),
                                    acceptTerms
                                )
                            },
                            enabled = !isBusy && applyCity.trim().length >= 2 && acceptTerms,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("partner_apply_submit_button")
                        ) {
                            Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Submit Partner Application")
                        }
                    }
                }
            }
        } else {
            item {
                val tone = when (myPartner.status.uppercase()) {
                    "ACTIVE" -> BadgeTone.SUCCESS
                    "SUSPENDED" -> BadgeTone.DANGER
                    else -> BadgeTone.WARNING
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.testTag("partner_summary_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = myPartner.partnerCode,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${myPartner.cityArea} • ${myPartner.tier} Tier (${myPartner.sharePercent.toInt()}% Share)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GenericStatusBadge(label = myPartner.status, tone = tone)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMetricCard(
                                title = "Gross Sales",
                                value = CurrencyFormatter.formatCentavos(myPartner.totalSalesCentavos),
                                icon = Icons.Filled.Payments,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                title = "Your Net Share",
                                value = CurrencyFormatter.formatCentavos(myPartner.totalShareCentavos),
                                icon = Icons.Filled.Savings,
                                accentColor = WiFastEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!myPartner.agreementAccepted) {
                            OutlinedButton(
                                onClick = { onAcceptAgreement(myPartner.id) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Accept Partner Agreement (v1.0)")
                            }
                        }
                    }
                }
            }
        }

        // Maintenance QR Code Generator & Download PNG Sticker
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder(),
                modifier = Modifier.testTag("partner_qr_generator_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Generate Maintenance QR Sticker",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Create a unique QR sticker for your PisoWiFi machine so WiFast technicians can scan and auto-fill machine details.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = qrMachineSerial,
                        onValueChange = { qrMachineSerial = it },
                        label = { Text("Machine Serial / Unit Code *") },
                        placeholder = { Text("e.g., PW-QC-UNIT-01") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("partner_qr_serial_input")
                    )
                    val maintenanceOptions = listOf(
                        "PREVENTIVE_MAINTENANCE" to "Preventive Maintenance",
                        "COINSLOT_CALIBRATION" to "Coinslot Calibration",
                        "SD_REFLASH" to "SD Card Re-flash",
                        "NETWORK_DIAGNOSTIC" to "Network & Router Check"
                    )
                    ExposedDropdownMenuBox(
                        expanded = qrTypeExpanded,
                        onExpandedChange = { qrTypeExpanded = !qrTypeExpanded }
                    ) {
                        OutlinedTextField(
                            value = maintenanceOptions.firstOrNull { it.first == qrMaintenanceType }?.second ?: qrMaintenanceType,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Maintenance Schedule Type") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = qrTypeExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = qrTypeExpanded,
                            onDismissRequest = { qrTypeExpanded = false }
                        ) {
                            maintenanceOptions.forEach { (code, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        qrMaintenanceType = code
                                        qrTypeExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val partnerCode = myPartner?.partnerCode.orEmpty().ifBlank { "WFP-PARTNER" }
                            val payload = PisoWifiPartnerHelper.buildMaintenanceQrPayload(
                                partnerCode = partnerCode,
                                machineSerial = qrMachineSerial,
                                maintenanceType = qrMaintenanceType,
                                cityArea = myPartner?.cityArea ?: defaultCity
                            )
                            generatedQrPayload = payload
                            if (myPartner != null) {
                                onRegisterMachineQr(myPartner, qrMachineSerial, payload)
                            }
                        },
                        enabled = !isBusy && qrMachineSerial.trim().isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("generate_partner_qr_button")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Generate QR Sticker")
                    }

                    QrStickerPreviewCard(
                        payload = generatedQrPayload,
                        title = "WiFast Maintenance QR",
                        subtitle = qrMachineSerial.trim().ifBlank { "PW-UNIT" }
                    )
                }
            }
        }

        // ROI Break-Even Calculator
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder(),
                modifier = Modifier.testTag("partner_roi_calculator_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "PisoWiFi ROI & Break-Even Calculator",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = roiCostInput,
                            onValueChange = { roiCostInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Unit Cost (₱)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = roiMonthlySalesInput,
                            onValueChange = { roiMonthlySalesInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Monthly Sales (₱)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = roiShareInput,
                            onValueChange = { roiShareInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Share %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Estimated Net Share: ₱${String.format(Locale.US, "%,.2f", roiResult.monthlyNetSharePesos)} / mo",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = WiFastEmerald
                            )
                            Text(
                                text = "Break-even: ${roiResult.paybackMonths} months • Annual ROI: ${roiResult.annualRoiPercent}%",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        if (salesLogs.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Partner Sales Logs (${salesLogs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(salesLogs.take(10), key = { it.id }) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Gross: ${CurrencyFormatter.formatCentavos(log.grossSalesCentavos)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono)
                            )
                            Text(
                                text = CurrencyFormatter.formatShortDate(log.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GenericStatusBadge(
                            label = "+${CurrencyFormatter.formatCentavos(log.shareEarnedCentavos)} share",
                            tone = BadgeTone.SUCCESS
                        )
                    }
                }
            }
        }

        if (payouts.isNotEmpty()) {
            item {
                Text(
                    text = "Partner Payout History (${payouts.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(payouts.take(10), key = { it.id }) { payout ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${CurrencyFormatter.formatCentavos(payout.amountCentavos)} via ${payout.method}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono)
                            )
                            if (payout.referenceNumber.isNotBlank()) {
                                Text("Ref: ${payout.referenceNumber}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        GenericStatusBadge(
                            label = payout.status,
                            tone = if (payout.status == "PAID") BadgeTone.SUCCESS else BadgeTone.INFO
                        )
                    }
                }
            }
        }
    }
}
