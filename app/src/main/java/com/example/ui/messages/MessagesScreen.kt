package com.example.ui.messages

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GenericStatusBadge
import com.example.util.CurrencyFormatter
import com.example.util.ImageAttachmentUtils

data class MessageRecipientOption(
    val uid: String,
    val displayName: String,
    val role: UserRole,
    val subtitle: String = ""
)

@Composable
fun MessagesScreen(
    currentUserId: String,
    isPrivilegedStaff: Boolean,
    conversations: List<DirectConversation>,
    selectedConversation: DirectConversation?,
    messages: List<DirectMessage>,
    recipientOptions: List<MessageRecipientOption>,
    isBusy: Boolean,
    onSelectConversation: (String?) -> Unit,
    onStartSupportConversation: () -> Unit,
    onStartDirectConversation: (targetUid: String, targetName: String, targetRole: UserRole) -> Unit,
    onSendMessage: (conversation: DirectConversation, text: String, attachmentBase64: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedConversation != null) {
        BackHandler { onSelectConversation(null) }
        ConversationThreadView(
            currentUserId = currentUserId,
            conversation = selectedConversation,
            messages = messages,
            isBusy = isBusy,
            onBack = { onSelectConversation(null) },
            onSend = { text, attachment -> onSendMessage(selectedConversation, text, attachment) },
            modifier = modifier
        )
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") }
    var showNewMessageDialog by remember { mutableStateOf(false) }

    val filteredConversations = remember(conversations, searchQuery, filterMode, currentUserId) {
        conversations.filter { conv ->
            val otherIds = conv.participantIds.filter { it != currentUserId }
            val otherRoles = otherIds.mapNotNull { conv.participantRoles[it] }
            val matchesFilter = when (filterMode) {
                "SUPPORT" -> conv.channelType == ConversationChannelType.SUPPORT.name
                "TECHNICIAN" -> otherRoles.any { it == UserRole.TECHNICIAN.name }
                "CUSTOMER" -> otherRoles.any { it == UserRole.CUSTOMER.name }
                "STAFF" -> otherRoles.any {
                    it in listOf(UserRole.ADMIN.name, UserRole.CO_ADMIN.name, UserRole.MANAGER.name)
                } || conv.channelType == ConversationChannelType.SUPPORT.name
                else -> true
            }
            val title = conversationDisplayTitle(conv, currentUserId)
            val matchesQuery = searchQuery.isBlank() ||
                title.contains(searchQuery.trim(), ignoreCase = true) ||
                conv.lastMessageText.contains(searchQuery.trim(), ignoreCase = true) ||
                conv.subject.contains(searchQuery.trim(), ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNewMessageDialog = true },
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                text = { Text("New Message") },
                modifier = Modifier.testTag("new_message_button")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("messages_inbox_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Messages",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Text directly with Customers, Technicians, Managers, and Administrators.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search messages or people") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("messages_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        label = { Text("All (${conversations.size})") }
                    )
                    FilterChip(
                        selected = filterMode == "SUPPORT",
                        onClick = { filterMode = "SUPPORT" },
                        label = { Text("Support") }
                    )
                    FilterChip(
                        selected = filterMode == "TECHNICIAN",
                        onClick = { filterMode = "TECHNICIAN" },
                        label = { Text("Technicians") }
                    )
                    FilterChip(
                        selected = filterMode == "CUSTOMER",
                        onClick = { filterMode = "CUSTOMER" },
                        label = { Text("Customers") }
                    )
                    FilterChip(
                        selected = filterMode == "STAFF",
                        onClick = { filterMode = "STAFF" },
                        label = { Text("Admins & Managers") }
                    )
                }
            }

            if (!isPrivilegedStaff) {
                item {
                    OutlinedCard(
                        onClick = onStartSupportConversation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_support_message_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SupportAgent,
                                contentDescription = "Message WiFast Support",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Message WiFast Admin & Manager Support",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Ask about bookings, payments, verification, or disputes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null
                            )
                        }
                    }
                }
            }

            if (filteredConversations.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No conversations yet",
                        subtitle = "Tap \"New Message\" to text a customer, technician, manager, or admin.",
                        actionLabel = "New Message",
                        onAction = { showNewMessageDialog = true }
                    )
                }
            } else {
                items(filteredConversations, key = { it.id }) { conv ->
                    val title = conversationDisplayTitle(conv, currentUserId)
                    val roleLabel = conversationCounterpartRoleLabel(conv, currentUserId)
                    val isUnread = currentUserId in conv.unreadBy ||
                        (isPrivilegedStaff && conv.channelType == ConversationChannelType.SUPPORT.name &&
                            "SUPPORT_TEAM" in conv.unreadBy)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectConversation(conv.id) }
                            .testTag("conversation_item_${conv.id}"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUnread) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = if (conv.channelType == ConversationChannelType.SUPPORT.name) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (conv.channelType == ConversationChannelType.SUPPORT.name) {
                                            Icons.Filled.SupportAgent
                                        } else {
                                            Icons.AutoMirrored.Filled.Chat
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isUnread) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    GenericStatusBadge(
                                        label = roleLabel,
                                        tone = if (conv.channelType == ConversationChannelType.SUPPORT.name) {
                                            BadgeTone.INFO
                                        } else {
                                            BadgeTone.SUCCESS
                                        }
                                    )
                                }
                                Text(
                                    text = conv.lastMessageText.ifBlank { "No messages yet — tap to start chatting." },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isUnread) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = CurrencyFormatter.formatDate(conv.updatedAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isUnread) {
                                        GenericStatusBadge(label = "Unread", tone = BadgeTone.WARNING)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewMessageDialog) {
        var recipientSearch by remember { mutableStateOf("") }
        val filteredRecipients = remember(recipientOptions, recipientSearch, currentUserId) {
            recipientOptions
                .filter { it.uid != currentUserId }
                .filter {
                    recipientSearch.isBlank() ||
                        it.displayName.contains(recipientSearch.trim(), ignoreCase = true) ||
                        it.role.label.contains(recipientSearch.trim(), ignoreCase = true) ||
                        it.subtitle.contains(recipientSearch.trim(), ignoreCase = true)
                }
        }
        AlertDialog(
            onDismissRequest = { showNewMessageDialog = false },
            title = { Text("Start New Message") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isPrivilegedStaff) {
                        Card(
                            onClick = {
                                showNewMessageDialog = false
                                onStartSupportConversation()
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_support_option")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.SupportAgent, contentDescription = null)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "WiFast Admin & Manager Support",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Direct support channel to Admins & Managers",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = recipientSearch,
                        onValueChange = { recipientSearch = it },
                        placeholder = { Text("Filter contacts by name or role") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recipient_search_input")
                    )

                    if (filteredRecipients.isEmpty()) {
                        Text(
                            text = "No matching contacts available yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("recipient_picker_list"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredRecipients, key = { it.uid }) { option ->
                                OutlinedCard(
                                    onClick = {
                                        showNewMessageDialog = false
                                        onStartDirectConversation(option.uid, option.displayName, option.role)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("recipient_option_${option.uid}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = option.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (option.subtitle.isNotBlank()) {
                                                Text(
                                                    text = option.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        GenericStatusBadge(label = option.role.label, tone = BadgeTone.INFO)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showNewMessageDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ConversationThreadView(
    currentUserId: String,
    conversation: DirectConversation,
    messages: List<DirectMessage>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSend: (text: String, attachmentBase64: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var messageInput by remember { mutableStateOf("") }
    var pendingAttachmentBase64 by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            pendingAttachmentBase64 = ImageAttachmentUtils.compressImageUriToBase64(context, uri).getOrDefault("")
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val title = conversationDisplayTitle(conversation, currentUserId)
    val counterpartRole = conversationCounterpartRoleLabel(conversation, currentUserId)

    Column(modifier = modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("messages_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to messages inbox"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = counterpartRole,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("direct_messages_thread_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Start the conversation",
                        subtitle = "Send a text message or attach a photo below."
                    )
                }
            } else {
                items(messages, key = { it.id.ifBlank { "${it.senderId}_${it.text.hashCode()}" } }) { msg ->
                    val isMine = msg.senderId == currentUserId
                    val roleLabel = UserRole.fromRaw(msg.senderRole).label
                    val bubbleColor = when {
                        isMine -> MaterialTheme.colorScheme.primaryContainer
                        msg.senderRole in listOf(UserRole.ADMIN.name, UserRole.CO_ADMIN.name, UserRole.MANAGER.name) ->
                            MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = bubbleColor,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.widthIn(max = 310.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${msg.senderName} • $roleLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (msg.attachmentBase64.isNotBlank()) {
                                    val bmp = remember(msg.attachmentBase64) {
                                        ImageAttachmentUtils.decodeBase64ToBitmap(msg.attachmentBase64)
                                    }
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Message attachment photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(150.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                }
                                if (msg.text.isNotBlank()) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Text(
                                    text = CurrencyFormatter.formatDate(msg.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick-reply chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("On my way", "Please confirm schedule", "Payment sent", "Job completed").forEach { quick ->
                AssistChip(
                    onClick = { messageInput = if (messageInput.isBlank()) quick else "$messageInput $quick" },
                    label = { Text(quick) }
                )
            }
        }

        if (pendingAttachmentBase64.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Photo attachment ready",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = { pendingAttachmentBase64 = "" }) { Text("Remove") }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("attach_direct_message_photo_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Attach photo")
                }
                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    placeholder = { Text("Write a text message...") },
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("direct_message_input")
                )
                IconButton(
                    onClick = {
                        onSend(messageInput, pendingAttachmentBase64)
                        messageInput = ""
                        pendingAttachmentBase64 = ""
                    },
                    enabled = !isBusy && (messageInput.trim().isNotEmpty() || pendingAttachmentBase64.isNotEmpty()),
                    modifier = Modifier.testTag("send_direct_message_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send text message",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun conversationDisplayTitle(conv: DirectConversation, currentUserId: String): String {
    if (conv.channelType == ConversationChannelType.SUPPORT.name) {
        val requesterName = conv.participantIds
            .firstOrNull { conv.participantRoles[it] !in listOf(UserRole.ADMIN.name, UserRole.CO_ADMIN.name, UserRole.MANAGER.name) }
            ?.let { conv.participantNames[it] }
        return if (currentUserId in conv.participantIds && requesterName != null && conv.participantNames[currentUserId] == requesterName) {
            "WiFast Admin & Manager Support"
        } else if (!requesterName.isNullOrBlank()) {
            "Support • $requesterName"
        } else {
            "WiFast Admin & Manager Support"
        }
    }
    val others = conv.participantIds.filter { it != currentUserId }
    val names = others.mapNotNull { conv.participantNames[it] }.filter { it.isNotBlank() }
    return if (names.isNotEmpty()) names.joinToString(", ") else conv.subject.ifBlank { "Direct Conversation" }
}

private fun conversationCounterpartRoleLabel(conv: DirectConversation, currentUserId: String): String {
    if (conv.channelType == ConversationChannelType.SUPPORT.name) return "Support"
    val others = conv.participantIds.filter { it != currentUserId }
    val roleRaw = others.firstOrNull()?.let { conv.participantRoles[it] }
    return if (roleRaw != null) UserRole.fromRaw(roleRaw).label else "Direct"
}
