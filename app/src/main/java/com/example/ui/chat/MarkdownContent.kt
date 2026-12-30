package com.example.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.extendedColors
import kotlinx.coroutines.delay

sealed interface MarkdownBlock {
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class BulletItem(val marker: String, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val lines = raw.split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.startsWith("```")) {
            flushParagraph()
            val language = trimmed.removePrefix("```").trim().ifBlank { "code" }
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            blocks.add(MarkdownBlock.CodeBlock(language, codeLines.joinToString("\n")))
            i++
            continue
        }

        val headingMatch = Regex("^#{1,3}\\s+(.+)$").matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            val hashes = trimmed.takeWhile { it == '#' }.length
            blocks.add(MarkdownBlock.Heading(hashes, headingMatch.groupValues[1]))
            i++
            continue
        }

        val bulletMatch = Regex("^[-*]\\s+(.+)$").matchEntire(trimmed)
        if (bulletMatch != null) {
            flushParagraph()
            blocks.add(MarkdownBlock.BulletItem("•", bulletMatch.groupValues[1]))
            i++
            continue
        }

        val numberedMatch = Regex("^(\\d+[.)])\\s+(.+)$").matchEntire(trimmed)
        if (numberedMatch != null) {
            flushParagraph()
            blocks.add(MarkdownBlock.BulletItem(numberedMatch.groupValues[1], numberedMatch.groupValues[2]))
            i++
            continue
        }

        if (trimmed.startsWith("> ")) {
            flushParagraph()
            blocks.add(MarkdownBlock.Quote(trimmed.removePrefix("> ").trim()))
            i++
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        paragraphBuffer.add(line)
        i++
    }

    flushParagraph()
    return blocks
}

@Composable
fun MarkdownContent(
    text: String,
    textColor: Color,
    compactCodeFont: Boolean,
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }
    val ext = MaterialTheme.extendedColors

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.CodeBlock -> CodeBlockCard(
                    language = block.language,
                    code = block.code,
                    compactCodeFont = compactCodeFont
                )
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = buildInlineAnnotatedString(
                            text = block.text,
                            linkColor = ext.linkColor,
                            inlineCodeBg = ext.inlineCodeBackground,
                            inlineCodeText = ext.inlineCodeText
                        ),
                        style = style.copy(color = textColor),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = ext.accentGlow,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = buildInlineAnnotatedString(
                                text = block.text,
                                linkColor = ext.linkColor,
                                inlineCodeBg = ext.inlineCodeBackground,
                                inlineCodeText = ext.inlineCodeText
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(color = textColor),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Spacer(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .background(ext.accentGlow, RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = buildInlineAnnotatedString(
                                text = block.text,
                                linkColor = ext.linkColor,
                                inlineCodeBg = ext.inlineCodeBackground,
                                inlineCodeText = ext.inlineCodeText
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = textColor.copy(alpha = 0.9f),
                                fontStyle = FontStyle.Italic
                            )
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotatedString(
                            text = block.text,
                            linkColor = ext.linkColor,
                            inlineCodeBg = ext.inlineCodeBackground,
                            inlineCodeText = ext.inlineCodeText
                        ),
                        style = MaterialTheme.typography.bodyLarge.copy(color = textColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    compactCodeFont: Boolean
) {
    val ext = MaterialTheme.extendedColors
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ext.codeBackground)
            .border(1.dp, ext.subtleBorder, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.codeHeaderBackground)
                .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = language.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = ext.codeText.copy(alpha = 0.85f)
                )
            )
            Surface(
                onClick = {
                    clipboard.setText(AnnotatedString(code))
                    copied = true
                },
                shape = RoundedCornerShape(8.dp),
                color = if (copied) ext.successColor.copy(alpha = 0.2f) else Color.Transparent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("copy_code_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = if (copied) "Code copied" else "Copy code",
                        tint = if (copied) ext.successColor else ext.codeText,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (copied) ext.successColor else ext.codeText
                        )
                    )
                }
            }
        }

        Text(
            text = code,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = if (compactCodeFont) 11.5.sp else 13.sp,
                lineHeight = if (compactCodeFont) 17.sp else 19.sp,
                color = ext.codeText
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        )
    }
}

private val INLINE_TOKEN_REGEX = Regex(
    """\[([^\]]+)]\((https?://[^\s)]+)\)|\*\*(.+?)\*\*|`([^`]+)`|\*([^*\n]+)\*|https?://[^\s<)]+"""
)

fun buildInlineAnnotatedString(
    text: String,
    linkColor: Color,
    inlineCodeBg: Color,
    inlineCodeText: Color
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val mdLabel = match.groups[1]?.value
        val mdUrl = match.groups[2]?.value
        val boldText = match.groups[3]?.value
        val codeText = match.groups[4]?.value
        val italicText = match.groups[5]?.value

        when {
            mdLabel != null && mdUrl != null -> {
                withLink(
                    LinkAnnotation.Url(
                        url = mdUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                ) { append(mdLabel) }
            }
            boldText != null -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(boldText)
                pop()
            }
            codeText != null -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        background = inlineCodeBg,
                        color = inlineCodeText,
                        fontSize = 13.sp
                    )
                )
                append(" $codeText ")
                pop()
            }
            italicText != null -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(italicText)
                pop()
            }
            else -> {
                var url = match.value
                var trailing = ""
                while (url.isNotEmpty() && url.last() in listOf('.', ',', '!', '?', ';', ':')) {
                    trailing = url.last() + trailing
                    url = url.dropLast(1)
                }
                withLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                ) { append(url) }
                if (trailing.isNotEmpty()) append(trailing)
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
