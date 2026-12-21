package com.gerd.domain.inquiry.listener

import com.gerd.domain.inquiry.entity.InquiryType
import com.gerd.domain.inquiry.event.InquirySubmittedEvent
import com.gerd.infra.monitoring.sentry.DiscordEmbed
import com.gerd.infra.monitoring.sentry.DiscordEmbedField
import com.gerd.infra.monitoring.sentry.DiscordWebhookMessage
import java.time.Instant

object InquiryDiscordMessageFactory {
    private const val CONTENT_PREVIEW_LENGTH = 200

    fun create(
        event: InquirySubmittedEvent,
        adminBaseUrl: String,
    ): DiscordWebhookMessage {
        val embed =
            DiscordEmbed(
                title = titleOf(event.type),
                description = preview(event.content),
                url = detailUrl(adminBaseUrl, event.inquiryId),
                color = colorOf(event.type),
                fields =
                    listOf(
                        DiscordEmbedField("이메일", event.email?.takeIf { it.isNotBlank() } ?: "-", true),
                        DiscordEmbedField("사진", if (event.imageCount > 0) "${event.imageCount}장" else "없음", true),
                    ),
                timestamp = Instant.now().toString(),
            )
        return DiscordWebhookMessage(listOf(embed))
    }

    private fun preview(content: String): String =
        if (content.length > CONTENT_PREVIEW_LENGTH) {
            val end =
                if (content[CONTENT_PREVIEW_LENGTH - 1].isHighSurrogate()) {
                    CONTENT_PREVIEW_LENGTH - 1
                } else {
                    CONTENT_PREVIEW_LENGTH
                }
            content.substring(0, end) + "…"
        } else {
            content
        }

    private fun detailUrl(
        adminBaseUrl: String,
        inquiryId: Long,
    ): String? =
        adminBaseUrl
            .trim()
            .trimEnd('/')
            .takeIf { it.isNotEmpty() }
            ?.let { "$it/admin/backoffice/inquiries/$inquiryId" }

    private fun titleOf(type: InquiryType): String =
        when (type) {
            InquiryType.FEATURE -> "💡 새 기능 제안"
            InquiryType.BUG -> "🐞 새 오류 신고"
            InquiryType.OTHER -> "💬 새 기타 문의"
        }

    private fun colorOf(type: InquiryType): Int =
        when (type) {
            InquiryType.FEATURE -> 0x3498DB
            InquiryType.BUG -> 0xE74C3C
            InquiryType.OTHER -> 0x95A5A6
        }
}
