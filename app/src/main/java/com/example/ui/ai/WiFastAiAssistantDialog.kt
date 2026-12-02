package com.example.ui.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AiAssistantUiState

private val QUICK_PROMPTS = listOf(
    "Troubleshoot PisoWiFi no internet",
    "Explain Pending, Ongoing, Completed stages",
    "What to include in a repair request?",
    "Checklist before technician arrival"
)

@Composable
fun WiFastAiAssistantDialog(
    uiState: AiAssistantUiState,
    roleContext: String,
    onAsk: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    var promptText by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "WiFast AI Assistant",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "WiFast AI Assistant",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$roleContext smart helper",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_assistant_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close AI Assistant"
                        )
                    }
                }

                Text(
                    text = "Quick topics",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QUICK_PROMPTS.forEachIndexed { idx, suggestion ->
                        SuggestionChip(
                            onClick = {
                                promptText = suggestion
                                onAsk(suggestion)
                            },
                            label = { Text(suggestion) },
                            modifier = Modifier.testTag("ai_quick_prompt_$idx")
                        )
                    }
                }

                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    label = { Text("Ask about repairs, diagnostics, or bookings") },
                    placeholder = { Text("e.g., Why does my Tubig dispenser coin slot reject coins?") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_assistant_prompt_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState !is AiAssistantUiState.Idle) {
                        OutlinedButton(
                            onClick = {
                                promptText = ""
                                onClear()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ai_assistant_clear_button")
                        ) {
                            Text("Clear")
                        }
                    }
                    Button(
                        onClick = { onAsk(promptText) },
                        enabled = promptText.isNotBlank() && uiState !is AiAssistantUiState.Loading,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_assistant_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (uiState is AiAssistantUiState.Loading) "Thinking..." else "Ask AI")
                    }
                }

                val isDarkSurface = MaterialTheme.colorScheme.surface.red < 0.3f
                val idleBg = if (isDarkSurface) androidx.compose.ui.graphics.Color(0xFF172540) else androidx.compose.ui.graphics.Color(0xFFF1F5F9)
                val idleFg = if (isDarkSurface) androidx.compose.ui.graphics.Color(0xFFE2E8F0) else androidx.compose.ui.graphics.Color(0xFF0F172A)
                val answerBg = if (isDarkSurface) androidx.compose.ui.graphics.Color(0xFF10203A) else androidx.compose.ui.graphics.Color(0xFFFFFFFF)
                val answerFg = if (isDarkSurface) androidx.compose.ui.graphics.Color(0xFFF8FAFC) else androidx.compose.ui.graphics.Color(0xFF0F172A)

                when (uiState) {
                    AiAssistantUiState.Idle -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = idleBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Ask a diagnostic, booking, quotation, or operational question above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = idleFg,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    AiAssistantUiState.Loading -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = idleBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Text(
                                    text = "Analyzing your WiFast request...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = idleFg
                                )
                            }
                        }
                    }

                    is AiAssistantUiState.Success -> {
                        ElevatedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_assistant_answer_card"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = answerBg,
                                contentColor = answerFg
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Answer",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = uiState.answer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = answerFg
                                )
                            }
                        }
                    }

                    is AiAssistantUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_assistant_error_card")
                        ) {
                            Text(
                                text = uiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
