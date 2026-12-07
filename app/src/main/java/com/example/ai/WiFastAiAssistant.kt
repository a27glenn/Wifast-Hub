package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

sealed interface AiAssistantUiState {
    data object Idle : AiAssistantUiState
    data object Loading : AiAssistantUiState
    data class Success(val prompt: String, val answer: String) : AiAssistantUiState
    data class Error(val message: String) : AiAssistantUiState
}

object WiFastAiLocalResolver {
    const val UNKNOWN_FALLBACK = "Sorry, it's not in my system."

    fun resolveKnownSystemAnswer(prompt: String): String? {
        val q = prompt.trim().lowercase()
        if (q.isBlank()) return null

        return when {
            q.contains("claim") || q.contains("open to tech") || q.contains("open for tech") ->
                "Open Board Claim Workflow: 1) Manager reviews a Pending job and taps 'Open to Techs'. " +
                    "2) An approved Technician in the department requests to claim the job. " +
                    "3) The Department Manager or Admin taps 'Approve Claim' to assign the technician and notify the customer."
            q.contains("lapu") || q.contains("city") || q.contains("branch") || q.contains("department") ->
                "Department & Branch Auto-Routing: When a customer requests a repair and enters a City or Branch " +
                    "(for example, 'Lapu-Lapu City'), WiFast automatically matches it to the Department whose Service Cities / Branches " +
                    "cover that area and routes alerts directly to that Department's Operations Managers."
            q.contains("mark completed") || q.contains("awaiting approval") || q.contains("quotation") || q.contains("quote") ->
                "Quotation & Completion Flow: Once a customer approves a quotation, older pending revisions are marked Superseded and the job moves to Approved. " +
                    "Technicians can also tap 'Mark Completed' directly from Inspection or Awaiting Customer Approval once finished."
            q.contains("edit job") || q.contains("remarks") ->
                "Edit Job Info & Remarks: Tap 'Edit / Remarks' on a repair card to open the pop-up dialog, update device model, problem details (5+ chars), city/area, department, schedule status, or dispatch remarks."
            q.contains("pisowifi") && (q.contains("partner") || q.contains("qr") || q.contains("revenue") || q.contains("payout")) ->
                "PisoWiFi Partners Hub: Dedicated PisoWiFi Partner Managers handle partner onboarding, monthly sales & payout revenue performance, downloadable WFP maintenance QR codes, and high-risk liability monitoring."
            q.contains("notification") && q.contains("customer") ->
                "Customer Notification Privacy: Customers only receive alerts tied to their own repair requests and product orders—internal manager dispatch, claim approvals, and unrelated customer orders are filtered out."
            else -> null
        }
    }

    fun isOutOfDomainQuery(prompt: String): Boolean {
        val q = prompt.trim().lowercase()
        if (q.isBlank()) return false
        val inDomainKeywords = listOf(
            "wifast", "repair", "pisowifi", "piso wifi", "tubig", "water", "vendo", "dispenser",
            "coinslot", "orange pi", "raspberry", "router", "wifi", "internet", "cellphone", "phone",
            "aircon", "computer", "laptop", "electronics", "cctv", "printer", "quote", "quotation",
            "pending", "ongoing", "completed", "approved", "technician", "tech", "manager", "admin",
            "partner", "department", "branch", "city", "claim", "qr", "payment", "gcash", "payout",
            "commission", "affiliate", "delivery", "order", "shop", "marketplace", "notification",
            "schedule", "remarks", "warranty", "fee", "install", "booking", "status", "checklist",
            "troubleshoot", "diagnos", "job"
        )
        return inDomainKeywords.none { it in q }
    }
}

class WiFastAiAssistant {
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "You are the WiFast Repair Hub assistant. " +
                        "Only answer questions that are clearly about WiFast Repair Hub workflows, services, " +
                        "troubleshooting (PisoWiFi, Tubig vending machines, routers, cellphones, computers, aircon, electronics), " +
                        "department/city/branch routing (e.g. Lapu-Lapu City routing to its matching department managers), " +
                        "Open to Techs -> Tech Claim -> Manager Approve Claim flow, quotations & Mark Completed, " +
                        "PisoWiFi Partners QR & revenue dashboard, orders, payments, or technician safety checklists. " +
                        "NEVER guess, invent, or answer general trivia/unrelated topics. " +
                        "If the question is outside WiFast Repair Hub or you are unsure of the system rule, reply ONLY with: " +
                        WiFastAiLocalResolver.UNKNOWN_FALLBACK
                )
            }
        )
    }

    suspend fun ask(prompt: String, roleContext: String = "Customer"): Result<String> {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter a question for the AI assistant."))
        }
        WiFastAiLocalResolver.resolveKnownSystemAnswer(cleanPrompt)?.let { deterministic ->
            return Result.success(deterministic)
        }
        if (WiFastAiLocalResolver.isOutOfDomainQuery(cleanPrompt)) {
            return Result.success(WiFastAiLocalResolver.UNKNOWN_FALLBACK)
        }
        return try {
            val responseText = withTimeout(60_000L) {
                val response = model.generateContent(
                    "Role workspace: $roleContext\nUser question: $cleanPrompt"
                )
                response.text?.trim().orEmpty()
            }
            if (responseText.isBlank()) {
                Result.success(WiFastAiLocalResolver.UNKNOWN_FALLBACK)
            } else {
                Result.success(responseText)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI request timed out", e)
            Result.success(WiFastAiLocalResolver.UNKNOWN_FALLBACK)
        } catch (e: Exception) {
            Log.e(TAG, "AI request failed", e)
            Result.success(WiFastAiLocalResolver.UNKNOWN_FALLBACK)
        }
    }

    companion object {
        const val UNKNOWN_FALLBACK = WiFastAiLocalResolver.UNKNOWN_FALLBACK
        private const val TAG = "WiFastAiAssistant"
    }
}

