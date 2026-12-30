package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.remote.ChatApiClient
import com.example.data.repository.ChatRepository
import com.example.model.ThemeMode
import com.example.ui.chat.ChatScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.MubasheerTheme
import com.example.viewmodel.ChatViewModel
import com.example.voice.VoiceManager
import kotlinx.serialization.Serializable

@Serializable
data object ChatRoute

@Serializable
data object SettingsRoute

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val context = LocalContext.current.applicationContext
            val chatViewModel: ChatViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        val db = AppDatabase.getInstance(context)
                        val apiClient = ChatApiClient()
                        val repository = ChatRepository(context, db.chatDao(), apiClient)
                        val settingsStore = SettingsDataStore(context)
                        val voiceManager = VoiceManager(context)
                        return ChatViewModel(repository, settingsStore, voiceManager) as T
                    }
                }
            )

            val settings by chatViewModel.settings.collectAsStateWithLifecycle()
            val useDarkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            MubasheerTheme(darkTheme = useDarkTheme) {
                val navController = rememberNavController()
                val messages by chatViewModel.messages.collectAsStateWithLifecycle()
                val conversations by chatViewModel.conversations.collectAsStateWithLifecycle()
                val activeConversationId by chatViewModel.activeConversationId.collectAsStateWithLifecycle()
                val inputText by chatViewModel.inputText.collectAsStateWithLifecycle()
                val pendingAttachment by chatViewModel.pendingAttachment.collectAsStateWithLifecycle()
                val isStreaming by chatViewModel.isStreaming.collectAsStateWithLifecycle()
                val statusText by chatViewModel.statusText.collectAsStateWithLifecycle()
                val userNotice by chatViewModel.userNotice.collectAsStateWithLifecycle()
                val connectionTestState by chatViewModel.connectionTestState.collectAsStateWithLifecycle()
                val availableVoices by chatViewModel.availableVoices.collectAsStateWithLifecycle()
                val voiceChatActive by chatViewModel.voiceChatActive.collectAsStateWithLifecycle()
                val isListening by chatViewModel.isListening.collectAsStateWithLifecycle()
                val isSpeaking by chatViewModel.isSpeaking.collectAsStateWithLifecycle()
                val ttsAvailable by chatViewModel.ttsAvailable.collectAsStateWithLifecycle()
                val voiceStatus by chatViewModel.voiceStatus.collectAsStateWithLifecycle()

                NavHost(
                    navController = navController,
                    startDestination = ChatRoute
                ) {
                    composable<ChatRoute> {
                        ChatScreen(
                            messages = messages,
                            conversations = conversations,
                            activeConversationId = activeConversationId,
                            inputText = inputText,
                            pendingAttachment = pendingAttachment,
                            isStreaming = isStreaming,
                            statusText = statusText,
                            userNotice = userNotice,
                            settings = settings,
                            availableVoices = availableVoices,
                            voiceChatActive = voiceChatActive,
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            ttsAvailable = ttsAvailable,
                            voiceStatus = voiceStatus,
                            onInputChange = chatViewModel::onInputChange,
                            onSendClick = chatViewModel::sendCurrentMessage,
                            onStopClick = chatViewModel::stopGeneration,
                            onRetryMessage = chatViewModel::retryMessage,
                            onNewChatClick = chatViewModel::startNewChat,
                            onSelectConversation = chatViewModel::selectConversation,
                            onRenameConversation = chatViewModel::renameConversation,
                            onDeleteConversation = chatViewModel::deleteConversation,
                            onAttachUri = chatViewModel::attachFromUri,
                            onClearAttachment = chatViewModel::clearAttachment,
                            onToggleWebSearch = chatViewModel::setWebSearchEnabled,
                            onStartDictation = chatViewModel::startDictation,
                            onRefreshVoices = chatViewModel::refreshVoices,
                            onSelectVoice = chatViewModel::selectVoice,
                            onPreviewVoice = chatViewModel::previewSelectedVoice,
                            onStartVoiceChat = chatViewModel::startVoiceChat,
                            onStopVoiceChat = chatViewModel::stopVoiceChat,
                            onSpeakMessage = chatViewModel::speakMessage,
                            onStopSpeaking = chatViewModel::stopSpeaking,
                            onNoticeShown = chatViewModel::clearNotice,
                            onNoticePost = chatViewModel::postNotice,
                            onOpenSettings = { navController.navigate(SettingsRoute) }
                        )
                    }
                    composable<SettingsRoute> {
                        SettingsScreen(
                            settings = settings,
                            connectionTestState = connectionTestState,
                            onSaveBackendUrl = chatViewModel::saveBackendUrl,
                            onTestConnection = chatViewModel::testBackendConnection,
                            onSelectThemeMode = chatViewModel::setThemeMode,
                            onToggleWebSearch = chatViewModel::setWebSearchEnabled,
                            onToggleCompactCodeFont = chatViewModel::setCompactCodeFont,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
