package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.local.ChatDao
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.remote.ApiChatMessage
import com.example.data.remote.ChatApiClient
import com.example.data.remote.HealthCheckResult
import com.example.data.remote.StreamEvent
import com.example.model.AttachmentType
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.MessageRole
import com.example.model.PendingAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

private const val MAX_SIDE_PX = 1600
private const val MAX_PAYLOAD_BYTES = 7 * 1024 * 1024
private const val MAX_HISTORY_SENT = 58

class ChatRepository(
    private val context: Context,
    private val chatDao: ChatDao,
    private val apiClient: ChatApiClient
) {
    val conversations: Flow<List<Conversation>> = chatDao.observeConversations().map { rows ->
        rows.map { row ->
            Conversation(
                id = row.id,
                title = row.title,
                createdAt = row.createdAt,
                updatedAt = row.updatedAt
            )
        }
    }

    fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> =
        chatDao.observeMessages(conversationId).map { rows ->
            rows.map { row -> row.toChatMessage() }
        }

    suspend fun getLatestConversation(): Conversation? =
        chatDao.getLatestConversation()?.let { row ->
            Conversation(row.id, row.title, row.createdAt, row.updatedAt)
        }

    suspend fun getMessagesOnce(conversationId: Long): List<ChatMessage> =
        chatDao.getMessagesOnce(conversationId).map { it.toChatMessage() }

    suspend fun createConversation(title: String = "New chat"): Long {
        val timestamp = System.currentTimeMillis()
        return chatDao.insertConversation(
            ConversationEntity(title = title, createdAt = timestamp, updatedAt = timestamp)
        )
    }

    suspend fun renameConversation(conversationId: Long, newTitle: String) {
        val trimmed = newTitle.trim().take(80).ifEmpty { "Untitled chat" }
        chatDao.renameConversation(conversationId, trimmed, System.currentTimeMillis())
    }

    suspend fun deleteConversation(conversationId: Long) {
        chatDao.deleteConversation(conversationId)
    }

    suspend fun addMessage(
        conversationId: Long,
        role: MessageRole,
        content: String,
        attachment: PendingAttachment? = null,
        isError: Boolean = false
    ): Long {
        val timestamp = System.currentTimeMillis()
        val messageId = chatDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = role.apiValue,
                content = content,
                attachmentName = attachment?.displayName,
                attachmentType = attachment?.type?.name,
                attachmentUri = attachment?.uriString,
                isError = isError,
                createdAt = timestamp
            )
        )
        chatDao.touchConversation(conversationId, timestamp)
        return messageId
    }

    suspend fun updateMessage(messageId: Long, content: String, isError: Boolean = false) {
        chatDao.updateMessageContent(messageId, content, isError)
    }

    suspend fun deleteMessage(messageId: Long) {
        chatDao.deleteMessage(messageId)
    }

    fun validateHttpsUrl(rawUrl: String): String? = apiClient.validateHttpsBaseUrl(rawUrl)

    suspend fun testConnection(baseUrl: String): HealthCheckResult = apiClient.checkHealth(baseUrl)

    fun streamReply(
        baseUrl: String,
        history: List<ApiChatMessage>,
        enableWebSearch: Boolean
    ): Flow<StreamEvent> = apiClient.streamChat(
        rawBaseUrl = baseUrl,
        messages = history.takeLast(MAX_HISTORY_SENT),
        enableWebSearch = enableWebSearch
    )

    suspend fun readAttachmentMetadata(uri: Uri, fallbackType: AttachmentType): PendingAttachment =
        withContext(Dispatchers.IO) {
            val contentResolver = context.contentResolver
            val resolvedMime = contentResolver.getType(uri).orEmpty().ifBlank {
                defaultMimeFor(fallbackType)
            }
            var fileName = defaultNameFor(fallbackType)
            var fileSize = 0L

            val projection = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameCol >= 0 && !cursor.isNull(nameCol)) {
                        fileName = cursor.getString(nameCol)
                    }
                    if (sizeCol >= 0 && !cursor.isNull(sizeCol)) {
                        fileSize = cursor.getLong(sizeCol)
                    }
                }
            }

            PendingAttachment(
                uriString = uri.toString(),
                displayName = fileName,
                mimeType = resolvedMime,
                type = fallbackType,
                sizeBytes = fileSize
            )
        }

    suspend fun encodeImageAsDataUrl(uriString: String): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        val contentResolver = context.contentResolver

        val probe = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, probe)
        } ?: throw IllegalStateException("Unable to open the selected image.")

        val longestEdge = max(probe.outWidth, probe.outHeight)
        var downsample = 1
        while (longestEdge / downsample > MAX_SIDE_PX) {
            downsample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = downsample }
        val decoded = contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: throw IllegalStateException("Unable to decode the selected image.")

        val buffer = ByteArrayOutputStream()
        var jpegQuality = 85
        try {
            decoded.compress(Bitmap.CompressFormat.JPEG, jpegQuality, buffer)
            while (buffer.size() > MAX_PAYLOAD_BYTES && jpegQuality > 40) {
                buffer.reset()
                jpegQuality -= 15
                decoded.compress(Bitmap.CompressFormat.JPEG, jpegQuality, buffer)
            }
        } finally {
            decoded.recycle()
        }

        val compressed = buffer.toByteArray()
        require(compressed.size <= MAX_PAYLOAD_BYTES) {
            "Image is still too large. Please pick a smaller image."
        }
        val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
        "data:image/jpeg;base64,$b64"
    }

    private fun defaultMimeFor(type: AttachmentType): String = when (type) {
        AttachmentType.IMAGE -> "image/jpeg"
        AttachmentType.VIDEO -> "video/mp4"
        AttachmentType.AUDIO -> "audio/mp4"
        AttachmentType.FILE -> "application/octet-stream"
    }

    private fun defaultNameFor(type: AttachmentType): String = when (type) {
        AttachmentType.IMAGE -> "Selected image"
        AttachmentType.VIDEO -> "Recorded video"
        AttachmentType.AUDIO -> "Recorded audio"
        AttachmentType.FILE -> "Selected file"
    }

    private fun MessageEntity.toChatMessage(): ChatMessage = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = MessageRole.fromApiValue(role),
        content = content,
        attachmentName = attachmentName,
        attachmentType = attachmentType?.let { raw ->
            AttachmentType.entries.firstOrNull { it.name == raw }
        },
        attachmentUri = attachmentUri,
        isError = isError,
        createdAt = createdAt
    )
}
