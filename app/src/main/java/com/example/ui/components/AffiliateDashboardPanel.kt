package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastBlue
import com.example.ui.theme.WiFastEmerald
import com.example.util.CurrencyFormatter

@Composable
fun AffiliateDashboardPanel(
    affiliateCode: String,
    inviteLink: String,
    referrals: List<AffiliateReferral>,
    referredByCode: String,
    platformSettings: PlatformSettings,
    isBusy: Boolean,
    onRedeemReferral: (String) -> Unit,
    modifier: Modifier = Modifier,
    affiliateProfile: AffiliateProfile? = null,
    payoutRequests: List<AffiliatePayoutRequest> = emptyList(),
    onOpenLinkInBrowser: ((String, String) -> Unit)? = null,
    onRequestPayout: ((String, String) -> Unit)? = null
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var redeemInput by remember { mutableStateOf("") }
    var showPayoutDialog by remember { mutableStateOf(false) }

    val totalReferredQty = referrals.size
    val appCount = remember(referrals) {
        referrals.count { it.referralType == AffiliateReferralType.APP_DOWNLOAD.name }
    }
    val productCount = remember(referrals) {
        referrals.count { it.referralType == AffiliateReferralType.PRODUCT_ORDER.name }
    }
    val repairCount = remember(referrals) {
        referrals.count { it.referralType == AffiliateReferralType.REPAIR_JOB.name }
    }
    val totalReferredAmountCentavos = remember(referrals) {
        referrals.sumOf { it.transactionAmountCentavos }
    }
    val totalCommissionCentavos = remember(referrals) {
        referrals.sumOf { it.commissionCentavos }
    }
    val paidCommissionCentavos = remember(referrals) {
        referrals.filter { it.status == AffiliateReferralStatus.PAID.name }
            .sumOf { it.commissionCentavos }
    }
    val availableCommissionCentavos = (totalCommissionCentavos - paidCommissionCentavos).coerceAtLeast(0L)
    val hasPendingPayout = remember(payoutRequests) {
        payoutRequests.any { it.status == PayoutStatus.PENDING.name }
    }
    val linkClicks = affiliateProfile?.clickCount ?: 0L
    val linkSignIns = affiliateProfile?.signInCount ?: 0L

    val appLink = remember(affiliateCode, platformSettings.appInviteBaseUrl, inviteLink) {
        if (platformSettings.appInviteBaseUrl.isNotBlank() && affiliateCode.isNotBlank()) {
            AffiliateCodeHelper.buildInviteLink(
                code = affiliateCode,
                targetType = AffiliateReferralType.APP_DOWNLOAD,
                customAppBaseUrl = platformSettings.appInviteBaseUrl,
                customProductBaseUrl = platformSettings.productShareBaseUrl
            )
        } else {
            AffiliateCodeHelper.normalizeBrowserUrl(inviteLink, AffiliateCodeHelper.APP_INVITE_BASE_URL)
        }
    }
    val shopLink = remember(affiliateCode, platformSettings.appInviteBaseUrl, platformSettings.productShareBaseUrl) {
        AffiliateCodeHelper.buildInviteLink(
            code = affiliateCode,
            targetType = AffiliateReferralType.PRODUCT_ORDER,
            customAppBaseUrl = platformSettings.appInviteBaseUrl,
            customProductBaseUrl = platformSettings.productShareBaseUrl
        )
    }
    val repairLink = remember(affiliateCode, platformSettings.appInviteBaseUrl, platformSettings.productShareBaseUrl) {
        AffiliateCodeHelper.buildInviteLink(
            code = affiliateCode,
            targetType = AffiliateReferralType.REPAIR_JOB,
            customAppBaseUrl = platformSettings.appInviteBaseUrl,
            customProductBaseUrl = platformSettings.productShareBaseUrl
        )
    }
    val flatCommissionCentavos = platformSettings.affiliateFlatCommissionCentavos.takeIf { it > 0L } ?: 5000L

    fun shareInvite(label: String, url: String) {
        val shareBody = "Join WiFast Repair Hub ($label) using my Affiliate ID: $affiliateCode\n$url"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "WiFast Repair Hub Invitation ($affiliateCode)")
            putExtra(Intent.EXTRA_TEXT, shareBody)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share WiFast Invite"))
        }.onFailure {
            Toast.makeText(context, "Unable to open share dialog.", Toast.LENGTH_SHORT).show()
        }
    }

    fun openInBrowser(url: String) {
        val normalized = AffiliateCodeHelper.normalizeBrowserUrl(url, AffiliateCodeHelper.APP_INVITE_BASE_URL)
        if (onOpenLinkInBrowser != null) {
            onOpenLinkInBrowser(affiliateCode, normalized)
        }
        runCatching {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized))
            context.startActivity(browserIntent)
        }.onFailure {
            Toast.makeText(context, "Unable to open browser for link.", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("affiliate_dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                shape = MaterialTheme.shapes.large
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "WiFast Affiliate Partner",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Share your browser link! Earn ${CurrencyFormatter.formatCentavos(flatCommissionCentavos)} when invited users sign in and book a repair or buy a product.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.CardGiftcard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Your Affiliate ID", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = affiliateCode.ifBlank { "Generating..." },
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("affiliate_my_code_text")
                                )
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(affiliateCode))
                                        Toast.makeText(context, "Affiliate ID copied: $affiliateCode", Toast.LENGTH_SHORT).show()
                                    },
                                    enabled = affiliateCode.isNotBlank(),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("affiliate_copy_code_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy ID")
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            Text("Universal Browser Invitation Link", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = appLink,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("affiliate_invite_link_text")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { shareInvite("App Download", appLink) },
                            enabled = affiliateCode.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("affiliate_share_app_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share App Invite")
                        }
                        FilledTonalButton(
                            onClick = { shareInvite("Product Shop", shopLink) },
                            enabled = affiliateCode.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("affiliate_share_shop_button")
                        ) {
                            Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Product Link")
                        }
                        FilledTonalButton(
                            onClick = { shareInvite("Repair Booking", repairLink) },
                            enabled = affiliateCode.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("affiliate_share_repair_button")
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Repair Link")
                        }
                        OutlinedButton(
                            onClick = { openInBrowser(appLink) },
                            enabled = affiliateCode.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("affiliate_open_browser_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Link")
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(appLink))
                                Toast.makeText(context, "Invitation link copied!", Toast.LENGTH_SHORT).show()
                            },
                            enabled = affiliateCode.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("affiliate_copy_link_button")
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Link")
                        }
                    }

                    Text(
                        text = "Commission Rule: ${CurrencyFormatter.formatCentavos(flatCommissionCentavos)} per referred booking or shop purchase • App Bonus ${CurrencyFormatter.formatCentavos(platformSettings.affiliateAppBonusCentavos)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard(
                    title = "Link Clicks",
                    value = linkClicks.toString(),
                    icon = Icons.Filled.TouchApp,
                    accentColor = WiFastBlue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("affiliate_clicks_card")
                )
                StatMetricCard(
                    title = "Sign-Ins via Link",
                    value = linkSignIns.toString(),
                    icon = Icons.Filled.HowToReg,
                    accentColor = WiFastEmerald,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("affiliate_signins_card")
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard(
                    title = "Quantity Referred",
                    value = totalReferredQty.toString(),
                    icon = Icons.Filled.GroupAdd,
                    accentColor = WiFastBlue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("affiliate_qty_card")
                )
                StatMetricCard(
                    title = "Referred Amount",
                    value = CurrencyFormatter.formatCentavos(totalReferredAmountCentavos),
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    accentColor = WiFastAmber,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("affiliate_amount_card")
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard(
                    title = "Total Commission",
                    value = CurrencyFormatter.formatCentavos(totalCommissionCentavos),
                    icon = Icons.Filled.Payments,
                    accentColor = WiFastEmerald,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("affiliate_commission_card")
                )
                StatMetricCard(
                    title = "Available / Paid",
                    value = "${CurrencyFormatter.formatCentavos(availableCommissionCentavos)} / ${CurrencyFormatter.formatCentavos(paidCommissionCentavos)}",
                    icon = Icons.Filled.AccountBalanceWallet,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("affiliate_balance_card")
                )
            }
        }

        if (onRequestPayout != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Affiliate Payout Request", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (hasPendingPayout) {
                                        "You have a pending payout request awaiting Manager review."
                                    } else {
                                        "Request withdrawal of ${CurrencyFormatter.formatCentavos(availableCommissionCentavos)} available commission."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { showPayoutDialog = true },
                                enabled = !isBusy && availableCommissionCentavos > 0L && !hasPendingPayout,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("affiliate_request_payout_button")
                            ) {
                                Text("Request Payout")
                            }
                        }
                        payoutRequests.take(3).forEach { req ->
                            val st = PayoutStatus.fromRaw(req.status)
                            val tone = when (st) {
                                PayoutStatus.PAID, PayoutStatus.APPROVED -> BadgeTone.SUCCESS
                                PayoutStatus.REJECTED -> BadgeTone.DANGER
                                PayoutStatus.PENDING -> BadgeTone.WARNING
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("affiliate_payout_status_${req.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${CurrencyFormatter.formatCentavos(req.amountCentavos)} • ${req.method}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (req.payoutReference.isNotBlank()) {
                                            Text("Ref: ${req.payoutReference}", style = MaterialTheme.typography.labelSmall)
                                        } else if (req.managerNotes.isNotBlank()) {
                                            Text(req.managerNotes, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    GenericStatusBadge(st.label, tone)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Breakdown: $appCount App Downloads • $productCount Product Orders • $repairCount Repair Bookings",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    if (referredByCode.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Verified, contentDescription = null, tint = WiFastEmerald, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Invited by Affiliate ID: $referredByCode",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WiFastEmerald,
                                modifier = Modifier.testTag("affiliate_redeemed_badge")
                            )
                        }
                    } else {
                        Text(
                            text = "Have an Invitation Link or Affiliate ID?",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Enter the Affiliate ID or paste the invitation link from the person who invited you to credit their app-download commission.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = redeemInput,
                                onValueChange = { redeemInput = it },
                                label = { Text("Referrer Affiliate ID or Link") },
                                placeholder = { Text("e.g., WF123456 or https://...?ref=...") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("affiliate_redeem_input")
                            )
                            Button(
                                onClick = {
                                    onRedeemReferral(redeemInput.trim())
                                    redeemInput = ""
                                },
                                enabled = !isBusy && AffiliateCodeHelper.extractCodeFromInput(redeemInput).length >= 4,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("affiliate_redeem_button")
                            ) {
                                Text("Redeem")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Referral Commission History (${referrals.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (referrals.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No referrals recorded yet",
                    subtitle = "Share your Affiliate ID or invitation link above. Commissions from app downloads, shop orders, and repair bookings appear here."
                )
            }
        } else {
            items(referrals, key = { it.id.ifBlank { "${it.referralType}_${it.relatedEntityId}_${it.referredUid}" } }) { ref ->
                val typeEnum = AffiliateReferralType.fromRaw(ref.referralType)
                val statusEnum = AffiliateReferralStatus.fromRaw(ref.status)
                val tone = when (statusEnum) {
                    AffiliateReferralStatus.PAID, AffiliateReferralStatus.APPROVED -> BadgeTone.SUCCESS
                    AffiliateReferralStatus.PENDING -> BadgeTone.WARNING
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("affiliate_referral_card_${ref.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GenericStatusBadge(label = typeEnum.label, tone = BadgeTone.INFO)
                            GenericStatusBadge(label = statusEnum.label, tone = tone)
                        }
                        Text(
                            text = buildString {
                                append(ref.referredName.ifBlank { "WiFast User" })
                                if (ref.relatedCode.isNotBlank()) {
                                    append(" • ${ref.relatedCode}")
                                }
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Transaction: ${CurrencyFormatter.formatCentavos(ref.transactionAmountCentavos)}" +
                                    if (ref.commissionPercent > 0L) " (${ref.commissionPercent}%)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "+${CurrencyFormatter.formatCentavos(ref.commissionCentavos)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = WiFastEmerald
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPayoutDialog && onRequestPayout != null) {
        var method by remember { mutableStateOf("GCash") }
        var accountDetails by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPayoutDialog = false },
            modifier = Modifier.testTag("affiliate_payout_dialog"),
            title = { Text("Request Affiliate Payout (${CurrencyFormatter.formatCentavos(availableCommissionCentavos)})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Managers will receive an instant notification to review and release your commission payout.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("GCash", "Bank Transfer").forEach { m ->
                            FilterChip(
                                selected = method == m,
                                onClick = { method = m },
                                label = { Text(m) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = accountDetails,
                        onValueChange = { accountDetails = it },
                        label = { Text("GCash Number / Bank Account *") },
                        placeholder = { Text("e.g., 0917 123 4567 - Juan Cruz") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("affiliate_payout_account_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestPayout(method, accountDetails.trim())
                        showPayoutDialog = false
                    },
                    enabled = accountDetails.trim().length >= 5,
                    modifier = Modifier.testTag("confirm_affiliate_payout_button")
                ) {
                    Text("Submit Request")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPayoutDialog = false }) { Text("Cancel") }
            }
        )
    }
}
