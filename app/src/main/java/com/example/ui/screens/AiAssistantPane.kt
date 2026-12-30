package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.engine.ChatMessage
import com.example.engine.ChatSender
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealPrimary
import com.example.viewmodel.AiAssistantState

@Composable
fun AiAssistantPane(
    state: AiAssistantState,
    currentApiKey: String,
    onSaveApiKey: (String) -> Unit,
    onInputChanged: (String) -> Unit,
    onSendMessage: () -> Unit,
    onClearChat: () -> Unit
) {
    var keyInput by remember(currentApiKey) { mutableStateOf(currentApiKey) }
    var keyVisible by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // API Key Configuration Card
        item {
            ToolCard {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gemini API Key", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Provide your own Gemini API key from Google AI Studio to power the AI assistant.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("API Key (AIzaSy...)") },
                    singleLine = true,
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }) {
                            Text(if (keyVisible) "Hide" else "Show", style = MaterialTheme.typography.labelSmall, color = TealPrimary)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("ai_apikey_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onSaveApiKey(keyInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.weight(1f).height(44.dp).testTag("ai_save_key_button")
                    ) {
                        Text("Save Key")
                    }
                    OutlinedButton(
                        onClick = onClearChat,
                        modifier = Modifier.height(44.dp).testTag("ai_clear_chat_button")
                    ) {
                        Text("Clear Chat")
                    }
                }
            }
        }

        // Chat Messages List
        items(state.messages, key = { it.id }) { msg ->
            val isUser = msg.sender == ChatSender.USER
            val isSystem = msg.sender == ChatSender.SYSTEM
            val alignment = if (isUser) Alignment.End else Alignment.Start
            val containerColor = when {
                isUser -> TealPrimary
                isSystem -> MaterialTheme.colorScheme.surfaceVariant
                else -> MaterialTheme.colorScheme.surface
            }
            val textColor = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface

            Column(
                horizontalAlignment = alignment,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = containerColor,
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = if (isUser) 0.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .border(
                            width = if (isUser || isSystem) 0.dp else 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!isUser) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = TealPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isSystem) "System" else "Gemini AI",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TealPrimary
                                )
                            } else {
                                Text(
                                    text = "You",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor
                        )
                    }
                }
            }
        }

        // Input & Send Bar
        item {
            ToolCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = state.inputText,
                        onValueChange = onInputChanged,
                        placeholder = { Text("Ask Gemini about your scans...") },
                        maxLines = 4,
                        modifier = Modifier.weight(1f).testTag("ai_prompt_input")
                    )
                    Button(
                        onClick = onSendMessage,
                        enabled = !state.isGenerating && state.inputText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        modifier = Modifier.height(56.dp).testTag("ai_send_button")
                    ) {
                        if (state.isGenerating) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Outlined.Send, contentDescription = "Send prompt", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
