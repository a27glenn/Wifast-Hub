package com.example.util

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLanguage(
    val code: String,
    val shortLabel: String,
    val displayName: String
) {
    ENGLISH("en", "EN", "English"),
    TAGALOG("tl", "TL", "Tagalog"),
    BISAYA("bis", "BIS", "Bisaya");

    companion object {
        fun fromCode(raw: String?): AppLanguage {
            val clean = raw.orEmpty().trim().lowercase()
            return when (clean) {
                "tl", "tagalog", "fil", "filipino" -> TAGALOG
                "bis", "bs", "bisaya", "ceb", "cebuano" -> BISAYA
                else -> ENGLISH
            }
        }
    }
}

object LanguagePreferences {
    private const val PREFS_NAME = "wifast_prefs"
    private const val KEY_LANGUAGE = "app_language"
    private val flow = MutableStateFlow(AppLanguage.ENGLISH)
    @Volatile
    private var loaded = false

    fun getLanguage(context: Context): AppLanguage {
        if (!loaded) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            flow.value = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code))
            loaded = true
        }
        return flow.value
    }

    fun observeLanguage(context: Context): StateFlow<AppLanguage> {
        getLanguage(context)
        return flow.asStateFlow()
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
        loaded = true
        flow.value = language
    }
}

data class LocalizedStrings(
    val appTitle: String,
    val chooseLanguage: String,
    val workspaceTab: String,
    val alertsTab: String,
    val roleButton: String,
    val signOut: String,
    val authTagline: String,
    val signInWithGoogle: String,
    val createUserRegister: String,
    val hideCreateUserForm: String,
    val selectWorkspacePrompt: String,
    val customerRole: String,
    val technicianRole: String,
    val managerRole: String,
    val partnerManagerRole: String,
    val collectorRole: String,
    val adminRole: String,
    val useDifferentGoogle: String,
    val tabRepairs: String,
    val tabTechs: String,
    val tabShop: String,
    val tabNewRequest: String,
    val tabReceipts: String,
    val tabAffiliate: String,
    val tabPartner: String,
    val tabFaq: String,
    val tabProfile: String,
    val needTechnicalRepair: String,
    val bookRepair: String,
    val standardServiceRates: String,
    val repairServiceAmount: String,
    val installationService: String,
    val bookInstallation: String,
    val partnerHubTitle: String,
    val partnerHubSubtitle: String,
    val grossSalesLabel: String,
    val yourNetShareLabel: String,
    val latestShareRateTitle: String,
    val partnerHistoryTitle: String,
    val totalGrossAmountLabel: String,
    val totalAmountSharedLabel: String,
    val grossAmountField: String,
    val amountSharedField: String,
    val billsField: String,
    val sharePctField: String,
    val resetHistory: String,
    val noPartnerHistoryTitle: String,
    val noPartnerHistorySub: String,
    val unifiedHistoryTitle: String,
    val payoutHistoryTitle: String,
    val collectorHistoryTitle: String,
    val sendDatedPayout: String,
    val payoutGrossLabel: String,
    val payoutAmountLabel: String
)

object AppTranslations {
    fun forLanguage(language: AppLanguage): LocalizedStrings = when (language) {
        AppLanguage.ENGLISH -> LocalizedStrings(
            appTitle = "WiFast Repair Hub",
            chooseLanguage = "Language",
            workspaceTab = "Workspace",
            alertsTab = "Alerts",
            roleButton = "Workspace / Role",
            signOut = "Sign out",
            authTagline = "Repair Services. Trusted Technicians. Reliable Solutions.",
            signInWithGoogle = "Sign in with Google",
            createUserRegister = "Create User (Register)",
            hideCreateUserForm = "Hide Create User Form",
            selectWorkspacePrompt = "Select which WiFast workspace you belong to:",
            customerRole = "Customer",
            technicianRole = "Technician",
            managerRole = "Manager",
            partnerManagerRole = "PisoWiFi Partner Manager",
            collectorRole = "Partner Collector Staff",
            adminRole = "Admin",
            useDifferentGoogle = "Use a different Google account",
            tabRepairs = "My Repairs",
            tabTechs = "Verified Techs",
            tabShop = "Shop",
            tabNewRequest = "New Request",
            tabReceipts = "Receipts",
            tabAffiliate = "Affiliate",
            tabPartner = "PisoWiFi Partner",
            tabFaq = "FAQ",
            tabProfile = "Profile",
            needTechnicalRepair = "Need a Technical Repair?",
            bookRepair = "Book Repair",
            standardServiceRates = "Standard Service Rates",
            repairServiceAmount = "Repair Service Amount",
            installationService = "Installation Service",
            bookInstallation = "Book Installation",
            partnerHubTitle = "PisoWiFi Partner Hub",
            partnerHubSubtitle = "Track vending revenue share, dated collector reports, ROI, and maintenance QR stickers.",
            grossSalesLabel = "Gross Sales",
            yourNetShareLabel = "Your Net Share",
            latestShareRateTitle = "Latest Share & Percentage Rate",
            partnerHistoryTitle = "Partner Share, Collection & Payout History",
            totalGrossAmountLabel = "Total Gross Amount",
            totalAmountSharedLabel = "Total Amount Shared",
            grossAmountField = "Gross Amount",
            amountSharedField = "Amount Shared",
            billsField = "Bills",
            sharePctField = "Share",
            resetHistory = "Reset History",
            noPartnerHistoryTitle = "No partner history entries yet",
            noPartnerHistorySub = "Dated shares, collector coin collections, rate updates, and payouts will appear here.",
            unifiedHistoryTitle = "Partner Share, Collection & Payout History",
            payoutHistoryTitle = "Partner Payout History",
            collectorHistoryTitle = "My Submitted Collection History",
            sendDatedPayout = "Send Payout",
            payoutGrossLabel = "Gross Sales Covered (PHP)",
            payoutAmountLabel = "Amount Shared / Payout (PHP) *"
        )

        AppLanguage.TAGALOG -> LocalizedStrings(
            appTitle = "WiFast Repair Hub",
            chooseLanguage = "Wika",
            workspaceTab = "Workspace",
            alertsTab = "Mga Alerto",
            roleButton = "Workspace / Papel",
            signOut = "Mag-sign out",
            authTagline = "Serbisyong Repair. Pinagkakatiwalaang Technician. Maaasahang Solusyon.",
            signInWithGoogle = "Mag-sign in gamit ang Google",
            createUserRegister = "Gumawa ng Account (Register)",
            hideCreateUserForm = "Itago ang Form",
            selectWorkspacePrompt = "Piliin kung aling WiFast workspace ang iyong gagamitin:",
            customerRole = "Kliyente (Customer)",
            technicianRole = "Technician",
            managerRole = "Manager",
            partnerManagerRole = "PisoWiFi Partner Manager",
            collectorRole = "Collector Staff ng Partner",
            adminRole = "Admin",
            useDifferentGoogle = "Gumamit ng ibang Google account",
            tabRepairs = "Mga Repair Ko",
            tabTechs = "Mga Technician",
            tabShop = "Tindahan",
            tabNewRequest = "Bagong Hiling",
            tabReceipts = "Mga Resibo",
            tabAffiliate = "Affiliate",
            tabPartner = "PisoWiFi Partner",
            tabFaq = "FAQ",
            tabProfile = "Profile",
            needTechnicalRepair = "Kailangan ng Serbisyong Repair?",
            bookRepair = "Mag-book ng Repair",
            standardServiceRates = "Karaniwang Presyo ng Serbisyo",
            repairServiceAmount = "Halaga ng Serbisyong Repair",
            installationService = "Serbisyo ng Pag-install",
            bookInstallation = "Mag-book ng Install",
            partnerHubTitle = "PisoWiFi Partner Hub",
            partnerHubSubtitle = "Subaybayan ang hatian ng kita, ulat ng collector, ROI, at mga QR sticker.",
            grossSalesLabel = "Kabuuang Benta (Gross)",
            yourNetShareLabel = "Iyong Kita (Share)",
            latestShareRateTitle = "Pinakabagong Share at Porsyento",
            partnerHistoryTitle = "Kasaysayan ng Partner Share, Koleksyon at Payout",
            totalGrossAmountLabel = "Kabuuang Gross na Halaga",
            totalAmountSharedLabel = "Kabuuang Halagang Ibinahagi",
            grossAmountField = "Kabuuang Gross",
            amountSharedField = "Halagang Ibinahagi",
            billsField = "Mga Bayarin",
            sharePctField = "Share",
            resetHistory = "I-reset ang Kasaysayan",
            noPartnerHistoryTitle = "Wala pang tala sa kasaysayan ng partner",
            noPartnerHistorySub = "Makikita rito ang mga naibahaging halaga, koleksyon ng barya, at payout ayon sa petsa.",
            unifiedHistoryTitle = "Kasaysayan ng Partner Share, Koleksyon at Payout",
            payoutHistoryTitle = "Kasaysayan ng Partner Payout",
            collectorHistoryTitle = "Kasaysayan ng Naipasang Koleksyon",
            sendDatedPayout = "Magpadala ng Payout",
            payoutGrossLabel = "Kabuuang Gross na Sakop (PHP)",
            payoutAmountLabel = "Halagang Ibinahagi / Payout (PHP) *"
        )

        AppLanguage.BISAYA -> LocalizedStrings(
            appTitle = "WiFast Repair Hub",
            chooseLanguage = "Pinulongan",
            workspaceTab = "Workspace",
            alertsTab = "Mga Pahibalo",
            roleButton = "Workspace / Papel",
            signOut = "Mag-sign out",
            authTagline = "Serbisyo sa Pag-ayo. Kasaligan nga mga Technician. Seguradong Solusyon.",
            signInWithGoogle = "Mag-sign in gamit ang Google",
            createUserRegister = "Paghimo og Account (Register)",
            hideCreateUserForm = "Tagoa ang Form",
            selectWorkspacePrompt = "Pilia kon asa nga WiFast workspace ka nahisakop:",
            customerRole = "Kustomer (Customer)",
            technicianRole = "Technician",
            managerRole = "Manager",
            partnerManagerRole = "PisoWiFi Partner Manager",
            collectorRole = "Collector Staff sa Partner",
            adminRole = "Admin",
            useDifferentGoogle = "Gamit og laing Google account",
            tabRepairs = "Akong mga Repair",
            tabTechs = "Mga Technician",
            tabShop = "Tindahan",
            tabNewRequest = "Bag-ong Hangyo",
            tabReceipts = "Mga Resibo",
            tabAffiliate = "Affiliate",
            tabPartner = "PisoWiFi Partner",
            tabFaq = "FAQ",
            tabProfile = "Profile",
            needTechnicalRepair = "Nagkinahanglan og Pag-ayo?",
            bookRepair = "Pag-book og Repair",
            standardServiceRates = "Standard nga Presyo sa Serbisyo",
            repairServiceAmount = "Bayad sa Serbisyo sa Repair",
            installationService = "Serbisyo sa Pag-instalar",
            bookInstallation = "Pag-book og Install",
            partnerHubTitle = "PisoWiFi Partner Hub",
            partnerHubSubtitle = "Subaya ang bahin sa kita, taho sa collector, ROI, ug mga QR sticker.",
            grossSalesLabel = "Kinatibuk-ang Halin (Gross)",
            yourNetShareLabel = "Imong Bahin (Share)",
            latestShareRateTitle = "Pinakabag-ong Share ug Porsyento",
            partnerHistoryTitle = "Kasaysayan sa Partner Share, Koleksyon ug Payout",
            totalGrossAmountLabel = "Kinatibuk-ang Gross nga Halin",
            totalAmountSharedLabel = "Kinatibuk-ang Bahin nga Gihatag",
            grossAmountField = "Kinatibuk-ang Gross",
            amountSharedField = "Bahin nga Gihatag",
            billsField = "Mga Balayronon",
            sharePctField = "Share",
            resetHistory = "I-reset ang Kasaysayan",
            noPartnerHistoryTitle = "Wala pay natala sa kasaysayan sa partner",
            noPartnerHistorySub = "Makita dinhi ang mga bahin nga gihatag, koleksyon sa sensilyo, ug payout kada petsa.",
            unifiedHistoryTitle = "Kasaysayan sa Partner Share, Koleksyon ug Payout",
            payoutHistoryTitle = "Kasaysayan sa Partner Payout",
            collectorHistoryTitle = "Kasaysayan sa Nasumite nga Koleksyon",
            sendDatedPayout = "Ipadala ang Payout",
            payoutGrossLabel = "Kinatibuk-ang Gross nga Sakop (PHP)",
            payoutAmountLabel = "Bahin nga Gihatag / Payout (PHP) *"
        )
    }
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.ENGLISH }
val LocalAppStrings = compositionLocalOf { AppTranslations.forLanguage(AppLanguage.ENGLISH) }

@Composable
fun HeaderLanguageSwitcher(
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val strings = LocalAppStrings.current
    Box(modifier = modifier) {
        TextButton(
            onClick = { expanded = true },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("header_language_switcher")
        ) {
            Icon(
                imageVector = Icons.Filled.Translate,
                contentDescription = "${strings.chooseLanguage}: ${currentLanguage.displayName}",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = currentLanguage.shortLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.testTag("header_language_menu")
        ) {
            AppLanguage.entries.forEach { lang ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${lang.displayName} (${lang.shortLabel})",
                            fontWeight = if (lang == currentLanguage) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    trailingIcon = if (lang == currentLanguage) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelectLanguage(lang)
                    },
                    modifier = Modifier.testTag("lang_option_${lang.code}")
                )
            }
        }
    }
}
