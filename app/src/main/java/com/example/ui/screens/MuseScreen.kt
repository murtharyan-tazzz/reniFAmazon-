package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChatMessage
import com.example.data.HandoffChannel
import com.example.data.HandoffDraft
import com.example.data.HandoffFormat
import com.example.data.HandoffStatus
import com.example.data.MuseHandoff
import com.example.data.MuseSettings
import com.example.data.SUPPORTED_MARKETPLACES
import com.example.data.SavedProduct
import com.example.data.UiState
import com.example.ui.components.ErrorBanner
import com.example.ui.components.StatusPill

private enum class MuseSection(val label: String) {
    ASSISTANT("Ask Muse Prep"),
    LOG("Handoff Log"),
    BRIDGE("Settings")
}

@Composable
fun MuseScreen(
    userEmail: String,
    userDisplayName: String,
    settings: MuseSettings,
    productsState: UiState<List<SavedProduct>>,
    handoffsState: UiState<List<MuseHandoff>>,
    chatMessages: List<ChatMessage>,
    isChatStreaming: Boolean,
    onSendChat: (String) -> Unit,
    onClearChat: () -> Unit,
    onSendBatchToMuse: (HandoffDraft) -> Unit,
    onSaveSettings: (MuseSettings) -> Unit,
    onDeleteHandoff: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSection by remember { mutableStateOf(MuseSection.ASSISTANT) }
    val savedProducts = (productsState as? UiState.Success)?.data.orEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Muse Hub",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Seamless bridge to your personal assistant",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (savedProducts.isNotEmpty()) {
                    Button(
                        onClick = {
                            onSendBatchToMuse(
                                HandoffDraft(
                                    title = "Vault Bundle (${savedProducts.size} items)",
                                    summary = "Curated shortlist exported from MuseCart.",
                                    itemCount = savedProducts.size.coerceAtMost(20),
                                    products = savedProducts.take(20)
                                )
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("export_all_to_muse_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync All")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MuseSection.entries.forEach { section ->
                    FilterChip(
                        selected = activeSection == section,
                        onClick = { activeSection = section },
                        label = { Text(section.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (section) {
                                    MuseSection.ASSISTANT -> Icons.Rounded.AutoAwesome
                                    MuseSection.LOG -> Icons.Rounded.History
                                    MuseSection.BRIDGE -> Icons.Rounded.Settings
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("muse_tab_${section.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (activeSection) {
                MuseSection.ASSISTANT -> MusePrepChatPane(
                    messages = chatMessages,
                    isStreaming = isChatStreaming,
                    vaultCount = savedProducts.size,
                    onSendMessage = onSendChat,
                    onClearChat = onClearChat,
                    onHandOffReply = { reply ->
                        onSendBatchToMuse(
                            HandoffDraft(
                                title = "Muse Prep Memo",
                                summary = reply.take(180),
                                itemCount = 1,
                                extraContext = reply
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )

                MuseSection.LOG -> MuseHandoffLogPane(
                    handoffsState = handoffsState,
                    onReshare = { h ->
                        onSendBatchToMuse(
                            HandoffDraft(
                                title = h.title,
                                summary = h.summary,
                                itemCount = h.itemCount.toInt().coerceAtLeast(1),
                                extraContext = h.payload
                            )
                        )
                    },
                    onDelete = onDeleteHandoff,
                    modifier = Modifier.weight(1f)
                )

                MuseSection.BRIDGE -> MuseSettingsPane(
                    userEmail = userEmail,
                    userDisplayName = userDisplayName,
                    settings = settings,
                    onSaveSettings = onSaveSettings,
                    onSignOut = onSignOut,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MusePrepChatPane(
    messages: List<ChatMessage>,
    isStreaming: Boolean,
    vaultCount: Int,
    onSendMessage: (String) -> Unit,
    onClearChat: () -> Unit,
    onHandOffReply: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var draftText by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current

    Column(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            StatusPill(
                                text = if (vaultCount > 0) "Grounded in $vaultCount saved items" else "AI Assistant Ready",
                                icon = Icons.Rounded.AutoAwesome
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Refine your shortlist before handing off to Muse",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Ask things like \"Summarize my top picks for Muse\", \"What should I double-check before buying?\", or \"Draft a concise buying reminder.\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                listOf(
                                    "Draft a brief for Muse",
                                    "Compare my saved items",
                                    "What should I verify?"
                                ).forEach { prompt ->
                                    OutlinedButton(
                                        onClick = { onSendMessage(prompt) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(prompt, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    val isUser = msg.isUser
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isUser) 18.dp else 6.dp,
                                bottomEnd = if (isUser) 6.dp else 18.dp
                            ),
                            color = if (isUser) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.widthIn(max = 520.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                if (!isUser && msg.text.isEmpty() && msg.isStreaming) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Thinking...", style = MaterialTheme.typography.bodySmall)
                                    }
                                } else {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isUser) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                                if (!isUser && !msg.isStreaming && msg.text.isNotBlank() && !msg.text.startsWith("Error:")) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { onHandOffReply(msg.text) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Send to Muse", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (messages.isNotEmpty()) {
                IconButton(
                    onClick = onClearChat,
                    enabled = !isStreaming
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset chat")
                }
            }
            OutlinedTextField(
                value = draftText,
                onValueChange = { draftText = it },
                placeholder = { Text("Ask Muse Prep AI...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draftText.isNotBlank() && !isStreaming) {
                            onSendMessage(draftText)
                            draftText = ""
                            focusManager.clearFocus()
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("muse_chat_input")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    if (draftText.isNotBlank() && !isStreaming) {
                        onSendMessage(draftText)
                        draftText = ""
                        focusManager.clearFocus()
                    }
                },
                enabled = draftText.isNotBlank() && !isStreaming,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("muse_chat_send_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun MuseHandoffLogPane(
    handoffsState: UiState<List<MuseHandoff>>,
    onReshare: (MuseHandoff) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (handoffsState) {
        UiState.Idle, UiState.Loading -> Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> Column(modifier = modifier.fillMaxWidth()) {
            ErrorBanner(message = handoffsState.message)
        }

        is UiState.Success -> {
            val list = handoffsState.data
            if (list.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("No handoffs logged yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Every briefing, compact summary, or JSON packet you share with Muse appears here for one-tap reuse.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(list, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(text = HandoffFormat.fromRaw(item.format).label)
                                        StatusPill(
                                            text = HandoffChannel.fromRaw(item.channel).label,
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        StatusPill(
                                            text = HandoffStatus.fromRaw(item.status).label,
                                            icon = Icons.Rounded.CheckCircle,
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                    IconButton(onClick = { onDelete(item.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete log entry",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.summary.isNotBlank()) {
                                    Text(
                                        text = item.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onReshare(item) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Re-send Packet")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MuseSettingsPane(
    userEmail: String,
    userDisplayName: String,
    settings: MuseSettings,
    onSaveSettings: (MuseSettings) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var preferredFormat by remember(settings.preferredFormat) {
        mutableStateOf(HandoffFormat.fromRaw(settings.preferredFormat))
    }
    var marketplace by remember(settings.marketplace) {
        mutableStateOf(settings.marketplace.ifBlank { "amazon.com" })
    }
    var deepLinkTemplate by remember(settings.deepLinkTemplate) {
        mutableStateOf(settings.deepLinkTemplate)
    }
    var webhookUrl by remember(settings.webhookUrl) {
        mutableStateOf(settings.webhookUrl)
    }
    var autoCopy by remember(settings.autoCopyOnShare) {
        mutableStateOf(settings.autoCopyOnShare)
    }
    var includePriceWatch by remember(settings.includePriceWatch) {
        mutableStateOf(settings.includePriceWatch)
    }

    LaunchedEffect(settings) {
        preferredFormat = HandoffFormat.fromRaw(settings.preferredFormat)
        marketplace = settings.marketplace.ifBlank { "amazon.com" }
        deepLinkTemplate = settings.deepLinkTemplate
        webhookUrl = settings.webhookUrl
        autoCopy = settings.autoCopyOnShare
        includePriceWatch = settings.includePriceWatch
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Default Handoff Format", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HandoffFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = preferredFormat == fmt,
                                onClick = { preferredFormat = fmt },
                                label = { Text(fmt.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Amazon Marketplace", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SUPPORTED_MARKETPLACES.forEach { domain ->
                            FilterChip(
                                selected = marketplace == domain,
                                onClick = { marketplace = domain },
                                label = { Text(domain) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = deepLinkTemplate,
                        onValueChange = { deepLinkTemplate = it },
                        label = { Text("Muse Deep-Link Template (optional)") },
                        placeholder = { Text("muse://import?data={payload}") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = webhookUrl,
                        onValueChange = { webhookUrl = it },
                        label = { Text("Muse HTTPS Webhook URL (optional)") },
                        placeholder = { Text("https://your-muse-endpoint.example/ingest") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-copy on share", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Keep payload in clipboard for instant pasting.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoCopy, onCheckedChange = { autoCopy = it })
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Include target prices", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Add price watch targets to Muse packets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = includePriceWatch, onCheckedChange = { includePriceWatch = it })
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            onSaveSettings(
                                settings.copy(
                                    preferredFormat = preferredFormat.name,
                                    marketplace = marketplace,
                                    deepLinkTemplate = deepLinkTemplate.trim(),
                                    webhookUrl = webhookUrl.trim(),
                                    autoCopyOnShare = autoCopy,
                                    includePriceWatch = includePriceWatch
                                )
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_muse_settings_button")
                    ) {
                        Text("Save Preferences")
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName.ifBlank { "Google Account" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = userEmail.ifBlank { "Signed in" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Out")
                    }
                }
            }
        }
    }
}
