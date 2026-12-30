package com.example.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AppSettings
import com.example.model.AttachmentType
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.PendingAttachment
import com.example.model.VoiceOption
import com.example.ui.attachments.AddToSessionSheet
import com.example.ui.history.HistorySheet
import com.example.ui.theme.extendedColors
import com.example.ui.voice.VoiceChatSheet
import java.io.File

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    conversations: List<Conversation>,
    activeConversationId: Long?,
    inputText: String,
    pendingAttachment: PendingAttachment?,
    isStreaming: Boolean,
    statusText: String,
    userNotice: String?,
    settings: AppSettings,
    availableVoices: List<VoiceOption>,
    voiceChatActive: Boolean,
    isListening: Boolean,
    isSpeaking: Boolean,
    ttsAvailable: Boolean,
    voiceStatus: String,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onStopClick: () -> Unit,
    onRetryMessage: (ChatMessage) -> Unit,
    onNewChatClick: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onRenameConversation: (Long, String) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onAttachUri: (Uri, AttachmentType) -> Unit,
    onClearAttachment: () -> Unit,
    onToggleWebSearch: (Boolean) -> Unit,
    onStartDictation: () -> Unit,
    onRefreshVoices: () -> Unit,
    onSelectVoice: (String) -> Unit,
    onPreviewVoice: () -> Unit,
    onStartVoiceChat: () -> Unit,
    onStopVoiceChat: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onNoticeShown: () -> Unit,
    onNoticePost: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = MaterialTheme.extendedColors

    var showAddSheet by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachUri(uri, AttachmentType.IMAGE)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val uri = pendingCameraUri
        if (captured && uri != null) {
            onAttachUri(uri, AttachmentType.IMAGE)
        }
        pendingCameraUri = null
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAttachUri(uri, AttachmentType.FILE)
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachUri(uri, AttachmentType.VIDEO)
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onAttachUri(uri, AttachmentType.AUDIO)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingMicAction?.invoke()
        } else {
            onNoticePost("Microphone permission was denied. Enable it in Android Settings for voice input.")
        }
        pendingMicAction = null
    }

    fun requestMicThen(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun launchCamera() {
        try {
            val dir = File(context.cacheDir, "captures").apply { mkdirs() }
            val tempFile = File.createTempFile("capture_", ".jpg", dir)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile
            )
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            onNoticePost("Unable to launch camera on this device.")
        }
    }

    LaunchedEffect(userNotice) {
        if (!userNotice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(userNotice)
            onNoticeShown()
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val backendConfigured = settings.backendBaseUrl.trim().startsWith("https://")

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { showHistorySheet = true },
                    modifier = Modifier.testTag("history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = stringResource(R.string.action_history)
                    )
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_mubasheer_icon_1798602918137),
                        contentDescription = "Mubasheer AI logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (backendConfigured) "OpenRouter · HTTPS" else "Setup required",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (backendConfigured) ext.successColor else ext.onWarningContainer
                            )
                        )
                    }
                }

                IconButton(
                    onClick = onNewChatClick,
                    modifier = Modifier.testTag("new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = stringResource(R.string.action_new_chat)
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.action_settings)
                    )
                }
            }

            // Banner if backend URL not yet set
            AnimatedVisibility(visible = !backendConfigured) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.warningContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenSettings() }
                        .testTag("backend_setup_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = ext.onWarningContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.backend_not_configured_banner),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = ext.onWarningContainer
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Chat conversation list
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
            ) {
                if (messages.isEmpty()) {
                    item(key = "welcome") {
                        WelcomeHeader()
                    }
                } else {
                    itemsIndexed(
                        items = messages,
                        key = { _, item -> item.id }
                    ) { index, message ->
                        MessageBubble(
                            message = message,
                            isStreamingMessage = isStreaming && index == messages.lastIndex && message.role.apiValue == "assistant",
                            isSpeaking = isSpeaking,
                            compactCodeFont = settings.compactCodeFont,
                            onSpeak = onSpeakMessage,
                            onStopSpeaking = onStopSpeaking,
                            onRetry = onRetryMessage
                        )
                    }
                }
            }

            // Attachment preview chip
            AnimatedVisibility(visible = pendingAttachment != null) {
                pendingAttachment?.let { attachment ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp)
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.border(
                                1.dp,
                                ext.subtleBorder,
                                RoundedCornerShape(14.dp)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AsyncImage(
                                    model = attachment.uriString,
                                    contentDescription = attachment.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Text(
                                    text = attachment.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp)
                                )
                                IconButton(
                                    onClick = onClearAttachment,
                                    modifier = Modifier.testTag("remove_attachment_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove attachment",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Composer bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.subtleBorder, RoundedCornerShape(28.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        IconButton(
                            onClick = { showAddSheet = true },
                            modifier = Modifier.testTag("attach_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.action_attach)
                            )
                        }

                        IconButton(
                            onClick = { onToggleWebSearch(!settings.webSearchEnabled) },
                            modifier = Modifier.testTag("composer_web_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = if (settings.webSearchEnabled) {
                                    "Web search enabled"
                                } else {
                                    "Enable web search"
                                },
                                tint = if (settings.webSearchEnabled) ext.accentGlow
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.composer_placeholder),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = onInputChange,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(ext.accentGlow),
                                maxLines = 5,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("message_input")
                            )
                        }

                        IconButton(
                            onClick = { requestMicThen(onStartDictation) },
                            modifier = Modifier.testTag("dictation_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.action_dictate),
                                tint = if (isListening && !voiceChatActive) ext.accentGlow
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = {
                                if (isListening && !voiceChatActive) onStartDictation()
                                showVoiceSheet = true
                            },
                            modifier = Modifier.testTag("voice_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = stringResource(R.string.action_voice_chat),
                                tint = if (voiceChatActive) ext.accentGlow
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val canSend = inputText.isNotBlank() || pendingAttachment != null
                        if (isStreaming) {
                            IconButton(
                                onClick = onStopClick,
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .background(MaterialTheme.colorScheme.error, CircleShape)
                                    .testTag("stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.action_stop),
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onSendClick,
                                enabled = canSend,
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .background(
                                        color = if (canSend) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = CircleShape
                                    )
                                    .testTag("send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = stringResource(R.string.action_send),
                                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = statusText.ifBlank { stringResource(R.string.disclaimer_note) },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (statusText.isNotBlank()) ext.accentGlow
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showAddSheet) {
        AddToSessionSheet(
            onDismiss = { showAddSheet = false },
            onCameraClick = { launchCamera() },
            onPhotosClick = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onFilesClick = { filePickerLauncher.launch(arrayOf("*/*")) },
            onRecordVideoClick = {
                videoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            onRecordAudioClick = { audioPickerLauncher.launch("audio/*") }
        )
    }

    if (showVoiceSheet) {
        VoiceChatSheet(
            availableVoices = availableVoices,
            selectedVoiceName = settings.preferredVoiceName,
            ttsAvailable = ttsAvailable,
            voiceChatActive = voiceChatActive,
            isListening = isListening,
            isSpeaking = isSpeaking,
            statusMessage = voiceStatus,
            onRefreshVoices = onRefreshVoices,
            onSelectVoice = onSelectVoice,
            onPreviewVoice = onPreviewVoice,
            onStartVoiceChat = { requestMicThen(onStartVoiceChat) },
            onStopVoiceChat = onStopVoiceChat,
            onDismiss = { showVoiceSheet = false }
        )
    }

    if (showHistorySheet) {
        HistorySheet(
            conversations = conversations,
            activeConversationId = activeConversationId,
            onSelectConversation = onSelectConversation,
            onNewChat = onNewChatClick,
            onRenameConversation = onRenameConversation,
            onDeleteConversation = onDeleteConversation,
            onDismiss = { showHistorySheet = false }
        )
    }
}

@Composable
private fun WelcomeHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 36.dp, bottom = 24.dp, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_mubasheer_icon_1798602918137),
            contentDescription = "Mubasheer AI",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(22.dp))
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.welcome_message),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            textAlign = TextAlign.Center
        )
    }
}
