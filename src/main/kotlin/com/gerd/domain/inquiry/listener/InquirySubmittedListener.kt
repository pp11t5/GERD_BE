package com.gerd.domain.inquiry.listener

import com.gerd.domain.inquiry.event.InquirySubmittedEvent
import com.gerd.infra.monitoring.sentry.DiscordWebhookClient
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

private val log = KotlinLogging.logger {}

@Component
class InquirySubmittedListener(
    private val discordWebhookClient: DiscordWebhookClient,
    @Value("\${inquiry.webhook.discord-url:}") private val webhookUrl: String,
    @Value("\${inquiry.webhook.admin-base-url:}") private val adminBaseUrl: String,
) {
    @Async("inquiryImageTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun onSubmitted(event: InquirySubmittedEvent) {
        if (webhookUrl.isBlank()) return
        try {
            discordWebhookClient.send(webhookUrl, InquiryDiscordMessageFactory.create(event, adminBaseUrl))
        } catch (exception: Exception) {
            log.error(exception) { "문의 Discord 알림 전송 실패: inquiryId=${event.inquiryId}" }
        }
    }
}
