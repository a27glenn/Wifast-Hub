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

class WiFastAiAssistant {
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "You are the WiFast Repair Hub smart service assistant. " +
                        "Help customers, technicians, and operations managers with clear, practical answers " +
                        "about repair booking, troubleshooting (PisoWiFi, Tubig vending machines, routers, " +
                        "cellphones, computers, aircon, electronics), quotation steps, 3-stage job tracking " +
                        "(Pending, Ongoing, Completed), payment verification, and technician safety checklists. " +
                        "Keep answers concise, polite, and actionable."
                )
            }
        )
    }

    suspend fun ask(prompt: String, roleContext: String = "Customer"): Result<String> {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter a question for the AI assistant."))
        }
        return try {
            val responseText = withTimeout(60_000L) {
                val response = model.generateContent(
                    "Role workspace: $roleContext\nUser question: $cleanPrompt"
                )
                response.text?.trim().orEmpty()
            }
            if (responseText.isBlank()) {
                Result.failure(IllegalStateException("Assistant returned an empty response. Please try again."))
            } else {
                Result.success(responseText)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI request timed out", e)
            Result.failure(Exception("AI assistant timed out after 60 seconds. Please try again."))
        } catch (e: Exception) {
            Log.e(TAG, "AI request failed", e)
            Result.failure(
                Exception(e.localizedMessage ?: "Unable to reach WiFast AI assistant right now.")
            )
        }
    }

    companion object {
        private const val TAG = "WiFastAiAssistant"
    }
}
