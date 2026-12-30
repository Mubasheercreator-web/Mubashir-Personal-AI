package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsDataStore
import com.example.data.remote.ApiChatMessage
import com.example.data.remote.ChatApiException
import com.example.data.remote.StreamEvent
import com.example.data.repository.ChatRepository
import com.example.model.AppSettings
import com.example.model.AttachmentType
import com.example.model.ChatMessage
import com.example.model.ConnectionTestState
import com.example.model.Conversation
import com.example.model.MessageRole
import com.example.model.PendingAttachment
import com.example.model.ThemeMode
import com.example.model.VoiceOption
import com.example.voice.VoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    private val settingsStore: SettingsDataStore,
    private val voiceManager: VoiceManager
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    val conversations: StateFlow<List<Conversation>> = repository.conversations.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _activeConversationId = MutableStateFlow<Long?>(null)
    val activeConversationId: StateFlow<Long?> = _activeConversationId.asStateFlow()

    val messages: StateFlow<List<ChatMessage>> = _activeConversationId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingAttachment?>(null)
    val pendingAttachment: StateFlow<PendingAttachment?> = _pendingAttachment.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _statusText = MutableStateFlow("")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _userNotice = MutableStateFlow<String?>(null)
    val userNotice: StateFlow<String?> = _userNotice.asStateFlow()

    private val _connectionTestState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val connectionTestState: StateFlow<ConnectionTestState> = _connectionTestState.asStateFlow()

    private val _voiceChatActive = MutableStateFlow(false)
    val voiceChatActive: StateFlow<Boolean> = _voiceChatActive.asStateFlow()

    private val _voiceStatus = MutableStateFlow("Choose a voice to begin.")
    val voiceStatus: StateFlow<String> = _voiceStatus.asStateFlow()

    val availableVoices: StateFlow<List<VoiceOption>> = voiceManager.availableVoices
    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val isSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val ttsAvailable: StateFlow<Boolean> = voiceManager.ttsAvailable

    private var streamJob: Job? = null

    init {
        viewModelScope.launch {
            val latest = repository.getLatestConversation()
            if (latest != null) {
                _activeConversationId.value = latest.id
            } else {
                _activeConversationId.value = repository.createConversation("New chat")
            }
        }
    }

    fun onInputChange(value: String) {
        _inputText.value = value
    }

    fun clearNotice() {
        _userNotice.value = null
    }

    fun postNotice(message: String) {
        _userNotice.value = message
    }

    fun startNewChat() {
        stopGeneration()
        stopVoiceChat()
        clearAttachment()
        _inputText.value = ""
        _statusText.value = ""
        viewModelScope.launch {
            val newId = repository.createConversation("New chat")
            _activeConversationId.value = newId
        }
    }

    fun selectConversation(conversationId: Long) {
        if (_activeConversationId.value == conversationId) return
        stopGeneration()
        clearAttachment()
        _statusText.value = ""
        _activeConversationId.value = conversationId
    }

    fun renameConversation(conversationId: Long, newTitle: String) {
        viewModelScope.launch {
            repository.renameConversation(conversationId, newTitle)
        }
    }

    fun deleteConversation(conversationId: Long) {
        viewModelScope.launch {
            val deletingActive = _activeConversationId.value == conversationId
            if (deletingActive) stopGeneration()
            repository.deleteConversation(conversationId)
            if (deletingActive) {
                val next = repository.getLatestConversation()
                _activeConversationId.value = next?.id ?: repository.createConversation("New chat")
            }
        }
    }

    fun attachFromUri(uri: Uri, type: AttachmentType) {
        viewModelScope.launch {
            try {
                val meta = repository.readAttachmentMetadata(uri, type)
                if (type != AttachmentType.IMAGE) {
                    _userNotice.value =
                        "\"${meta.displayName}\" was selected, but your current server.js backend only sends image attachments to OpenRouter. Files, video, and audio uploads require a backend update."
                    return@launch
                }
                if (meta.sizeBytes > 12L * 1024L * 1024L) {
                    _userNotice.value = "Please pick an image smaller than 12 MB."
                    return@launch
                }
                _pendingAttachment.value = meta
            } catch (_: Exception) {
                _userNotice.value = "Unable to read the selected attachment."
            }
        }
    }

    fun clearAttachment() {
        _pendingAttachment.value = null
    }

    fun sendCurrentMessage() {
        sendMessageInternal(
            rawText = _inputText.value,
            attachment = _pendingAttachment.value,
            speakWhenDone = false
        )
    }

    fun sendPromptText(prompt: String, speakWhenDone: Boolean = false) {
        sendMessageInternal(
            rawText = prompt,
            attachment = null,
            speakWhenDone = speakWhenDone
        )
    }

    fun retryMessage(failedAssistantMessage: ChatMessage) {
        if (_isStreaming.value) return
        viewModelScope.launch {
            val conversationId = failedAssistantMessage.conversationId
            val allMessages = repository.getMessagesOnce(conversationId)
            val failedIndex = allMessages.indexOfFirst { it.id == failedAssistantMessage.id }
            val previousUser = if (failedIndex > 0) {
                allMessages.subList(0, failedIndex).lastOrNull { it.role == MessageRole.USER }
            } else null

            if (previousUser == null) {
                _userNotice.value = "Nothing to retry for that message."
                return@launch
            }

            repository.deleteMessage(failedAssistantMessage.id)
            runStreamForConversation(
                conversationId = conversationId,
                imageUriToEncode = previousUser.attachmentUri?.takeIf {
                    previousUser.attachmentType == AttachmentType.IMAGE
                },
                speakWhenDone = _voiceChatActive.value
            )
        }
    }

    fun stopGeneration() {
        val activeJob = streamJob
        if (activeJob != null && activeJob.isActive) {
            activeJob.cancel()
        }
        streamJob = null
        _isStreaming.value = false
        _statusText.value = ""
    }

    private fun sendMessageInternal(
        rawText: String,
        attachment: PendingAttachment?,
        speakWhenDone: Boolean
    ) {
        if (_isStreaming.value) return
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() && attachment == null) return

        val prompt = trimmed.ifEmpty { "Please describe and analyze this image." }
        _inputText.value = ""
        _pendingAttachment.value = null

        viewModelScope.launch {
            val conversationId = _activeConversationId.value
                ?: repository.createConversation("New chat").also { _activeConversationId.value = it }

            val existing = repository.getMessagesOnce(conversationId)
            if (existing.isEmpty()) {
                repository.renameConversation(conversationId, buildTitleFromPrompt(prompt))
            }

            repository.addMessage(
                conversationId = conversationId,
                role = MessageRole.USER,
                content = prompt,
                attachment = attachment
            )

            runStreamForConversation(
                conversationId = conversationId,
                imageUriToEncode = attachment?.uriString?.takeIf { attachment.type == AttachmentType.IMAGE },
                speakWhenDone = speakWhenDone
            )
        }
    }

    private fun runStreamForConversation(
        conversationId: Long,
        imageUriToEncode: String?,
        speakWhenDone: Boolean
    ) {
        val currentSettings = settings.value
        val validUrl = repository.validateHttpsUrl(currentSettings.backendBaseUrl)

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _isStreaming.value = true
            _statusText.value = if (currentSettings.webSearchEnabled) {
                "Searching web & thinking…"
            } else {
                "Thinking…"
            }

            if (validUrl == null) {
                val hint = "No HTTPS backend URL is configured yet. Open Settings and enter your hosted server.js URL (for example, https://your-app.onrender.com)."
                repository.addMessage(
                    conversationId = conversationId,
                    role = MessageRole.ASSISTANT,
                    content = hint,
                    isError = true
                )
                _isStreaming.value = false
                _statusText.value = ""
                if (speakWhenDone && _voiceChatActive.value) {
                    _voiceStatus.value = "Set your HTTPS backend URL in Settings first."
                }
                return@launch
            }

            val assistantMessageId = repository.addMessage(
                conversationId = conversationId,
                role = MessageRole.ASSISTANT,
                content = ""
            )

            val accumulated = StringBuilder()

            try {
                val storedHistory = repository.getMessagesOnce(conversationId)
                    .filter { it.id != assistantMessageId && !it.isError }

                val encodedImage = if (!imageUriToEncode.isNullOrBlank()) {
                    _statusText.value = "Preparing image…"
                    repository.encodeImageAsDataUrl(imageUriToEncode)
                } else null

                _statusText.value = if (currentSettings.webSearchEnabled) {
                    "Searching web & thinking…"
                } else {
                    "Connecting to Mubasheer AI…"
                }

                val apiMessages = storedHistory.mapIndexed { idx, msg ->
                    ApiChatMessage(
                        role = msg.role,
                        content = msg.content,
                        imageDataUrl = if (idx == storedHistory.lastIndex) encodedImage else null
                    )
                }

                repository.streamReply(
                    baseUrl = validUrl,
                    history = apiMessages,
                    enableWebSearch = currentSettings.webSearchEnabled
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Token -> {
                            accumulated.append(event.text)
                            _statusText.value = "Streaming reply…"
                            repository.updateMessage(
                                messageId = assistantMessageId,
                                content = accumulated.toString(),
                                isError = false
                            )
                        }
                        StreamEvent.Done -> Unit
                    }
                }

                val finalReply = accumulated.toString()
                if (finalReply.isBlank()) {
                    throw ChatApiException("Mubasheer AI returned an empty response. Please try again.")
                }

                if (speakWhenDone && _voiceChatActive.value) {
                    _voiceStatus.value = "Speaking… Tap microphone or Speak button to interrupt."
                    voiceManager.speak(
                        text = finalReply,
                        preferredVoiceName = currentSettings.preferredVoiceName,
                        onComplete = {
                            if (_voiceChatActive.value) {
                                beginVoiceChatTurn()
                            }
                        }
                    )
                }
            } catch (e: CancellationException) {
                val partial = accumulated.toString()
                if (partial.isBlank()) {
                    repository.deleteMessage(assistantMessageId)
                }
                throw e
            } catch (e: Exception) {
                val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Sorry, I couldn't connect to your backend. Check your HTTPS URL and try again."
                repository.updateMessage(
                    messageId = assistantMessageId,
                    content = message,
                    isError = true
                )
                if (_voiceChatActive.value) {
                    _voiceStatus.value = "Couldn't get a reply. Ready to listen again."
                }
            } finally {
                _isStreaming.value = false
                _statusText.value = ""
            }
        }
    }

    fun startDictation() {
        if (_voiceChatActive.value) {
            _userNotice.value = "Stop voice chat before using dictation."
            return
        }
        if (voiceManager.isListening.value) {
            voiceManager.stopListening()
            _statusText.value = ""
            return
        }
        _statusText.value = "Listening… speak your message."
        voiceManager.startListening(
            onResult = { spoken ->
                val current = _inputText.value.trim()
                _inputText.value = listOf(current, spoken).filter { it.isNotBlank() }.joinToString(" ")
            },
            onError = { msg -> _userNotice.value = msg },
            onEnded = { if (!_isStreaming.value) _statusText.value = "" }
        )
    }

    fun refreshVoices() {
        voiceManager.loadVoices()
    }

    fun selectVoice(voiceName: String) {
        viewModelScope.launch {
            settingsStore.updatePreferredVoice(voiceName)
        }
    }

    fun previewSelectedVoice() {
        val voice = settings.value.preferredVoiceName
        _voiceStatus.value = "Playing voice preview…"
        voiceManager.previewVoice(voice) {
            _voiceStatus.value = if (_voiceChatActive.value) "Listening…" else "Voice preview finished."
        }
    }

    fun startVoiceChat() {
        if (!voiceManager.isRecognitionAvailable) {
            _voiceStatus.value = "Speech recognition is not available on this device."
            return
        }
        _voiceChatActive.value = true
        beginVoiceChatTurn()
    }

    private fun beginVoiceChatTurn() {
        if (!_voiceChatActive.value) return
        _voiceStatus.value = "Listening…"
        voiceManager.startListening(
            onResult = { spoken ->
                if (_voiceChatActive.value && spoken.isNotBlank()) {
                    _voiceStatus.value = "Thinking…"
                    sendPromptText(spoken, speakWhenDone = true)
                }
            },
            onError = { msg ->
                _voiceStatus.value = msg
            },
            onEnded = {
                if (_voiceChatActive.value && !_isStreaming.value && !voiceManager.isSpeaking.value) {
                    _voiceStatus.value = "Tap Start voice chat to speak again."
                }
            }
        )
    }

    fun stopVoiceChat() {
        _voiceChatActive.value = false
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        _voiceStatus.value = "Voice chat stopped."
    }

    fun speakMessage(text: String) {
        voiceManager.speak(
            text = text,
            preferredVoiceName = settings.value.preferredVoiceName
        )
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun saveBackendUrl(url: String) {
        viewModelScope.launch {
            settingsStore.updateBackendUrl(url)
            _connectionTestState.value = ConnectionTestState.Idle
        }
    }

    fun testBackendConnection(rawUrl: String) {
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestState.Testing
            val result = repository.testConnection(rawUrl)
            _connectionTestState.value = if (result.ok) {
                settingsStore.updateBackendUrl(rawUrl)
                ConnectionTestState.Success(result.message, result.webSearchConfigured)
            } else {
                ConnectionTestState.Error(result.message)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.updateThemeMode(mode) }
    }

    fun setWebSearchEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateWebSearchEnabled(enabled) }
    }

    fun setCompactCodeFont(compact: Boolean) {
        viewModelScope.launch { settingsStore.updateCompactCodeFont(compact) }
    }

    private fun buildTitleFromPrompt(prompt: String): String {
        val singleLine = prompt.replace(Regex("\\s+"), " ").trim()
        return if (singleLine.length <= 42) singleLine else "${singleLine.take(39)}…"
    }

    override fun onCleared() {
        streamJob?.cancel()
        voiceManager.destroy()
        super.onCleared()
    }
}
