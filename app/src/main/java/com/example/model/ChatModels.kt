package com.example.model

enum class MessageRole(val apiValue: String) {
    USER("user"),
    ASSISTANT("assistant");

    companion object {
        fun fromApiValue(raw: String): MessageRole =
            entries.firstOrNull { it.apiValue == raw } ?: ASSISTANT
    }
}

enum class AttachmentType {
    IMAGE,
    FILE,
    VIDEO,
    AUDIO
}

data class PendingAttachment(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val type: AttachmentType,
    val sizeBytes: Long
)

data class ChatMessage(
    val id: Long = 0L,
    val conversationId: Long,
    val role: MessageRole,
    val content: String,
    val attachmentName: String? = null,
    val attachmentType: AttachmentType? = null,
    val attachmentUri: String? = null,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class Conversation(
    val id: Long = 0L,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class AppSettings(
    val backendBaseUrl: String = "",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val webSearchEnabled: Boolean = false,
    val preferredVoiceName: String = "",
    val compactCodeFont: Boolean = false
)

data class VoiceOption(
    val name: String,
    val label: String,
    val localeTag: String
)

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val message: String, val webSearchConfigured: Boolean) : ConnectionTestState
    data class Error(val message: String) : ConnectionTestState
}
