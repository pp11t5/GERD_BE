package com.gerd.domain.inquiry.listener

import com.gerd.domain.inquiry.entity.InquiryType
import com.gerd.domain.inquiry.event.InquirySubmittedEvent
import com.gerd.infra.monitoring.sentry.DiscordWebhookClient
import com.gerd.infra.monitoring.sentry.DiscordWebhookMessage
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@ExtendWith(MockitoExtension::class)
class InquirySubmittedListenerTest {
    @Mock
    private lateinit var discordWebhookClient: DiscordWebhookClient

    private val event = InquirySubmittedEvent(1L, InquiryType.FEATURE, "내용", null, 0)

    private fun listener(webhookUrl: String) = InquirySubmittedListener(discordWebhookClient, webhookUrl, "https://admin.test")

    @Test
    fun `웹훅 URL이 설정되어 있으면 Discord로 보낸다`() {
        listener("https://discord.test/hook").onSubmitted(event)

        val message = argumentCaptor<DiscordWebhookMessage>()
        verify(discordWebhookClient).send(org.mockito.kotlin.eq("https://discord.test/hook"), message.capture())
        assert(
            message.firstValue.embeds
                .single()
                .url == "https://admin.test/admin/backoffice/inquiries/1",
        )
    }

    @Test
    fun `웹훅 URL이 비어 있으면 보내지 않는다`() {
        listener("").onSubmitted(event)

        verify(discordWebhookClient, never()).send(any(), any())
    }

    @Test
    fun `전송 중 예외가 나도 밖으로 던지지 않는다`() {
        whenever(discordWebhookClient.send(any(), any())).thenThrow(IllegalStateException("boom"))

        assertThatCode { listener("https://discord.test/hook").onSubmitted(event) }.doesNotThrowAnyException()
    }
}
