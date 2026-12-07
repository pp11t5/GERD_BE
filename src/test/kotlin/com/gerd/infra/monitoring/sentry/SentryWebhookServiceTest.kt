package com.gerd.infra.monitoring.sentry

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.verify
import tools.jackson.databind.json.JsonMapper
import java.nio.charset.StandardCharsets
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@ExtendWith(MockitoExtension::class)
class SentryWebhookServiceTest {

    @Mock
    private lateinit var discordWebhookClient: DiscordWebhookClient

    private val properties = SentryWebhookProperties(secret = "webhook-secret")
    private lateinit var service: SentryWebhookService

    @BeforeEach
    fun setUp() {
        service = SentryWebhookService(properties, discordWebhookClient, JsonMapper.builder().build())
    }

    @Nested
    inner class `receive` {

        @Test
        fun `유효한 Sentry 서명이면 Discord 임베드 메시지로 전달한다`() {
            val payload = """
                {
                  "data": {
                    "issue": {
                      "title": "유효하지 않은 Refresh Token입니다.",
                      "web_url": "https://sentry.io/issues/1",
                      "project": { "slug": "gerd" }
                    },
                    "event": {
                      "message": "AUTH401_5",
                      "level": "error",
                      "tags": [["environment", "staging"]]
                    }
                  }
                }
            """.trimIndent().toByteArray()

            val accepted = service.receive(payload, signatureOf(payload))

            assertThat(accepted).isTrue()
            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            val embed = captor.firstValue.embeds.single()
            assertThat(embed.title).isEqualTo("🚨 유효하지 않은 Refresh Token입니다.")
            assertThat(embed.description).isEqualTo("AUTH401_5")
            assertThat(embed.url).isEqualTo("https://sentry.io/issues/1")
            assertThat(embed.fields).containsExactly(
                DiscordEmbedField("Project", "gerd", true),
                DiscordEmbedField("Environment", "staging", true),
                DiscordEmbedField("Level", "error", true),
            )
        }

        @Test
        fun `event의 environment 필드를 Discord 임베드에 표시한다`() {
            val payload = """
                {
                  "data": {
                    "issue": { "title": "서버 오류", "project": { "slug": "gerd" } },
                    "event": { "environment": "production" }
                  }
                }
            """.trimIndent().toByteArray()

            service.receive(payload, signatureOf(payload))

            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            assertThat(captor.firstValue.embeds.single().fields)
                .contains(DiscordEmbedField("Environment", "production", true))
        }

        @Test
        fun `릴리스, 발생 위치, 런북, 시각을 임베드에 담고 레벨에 맞게 꾸민다`() {
            properties.runbookUrl = "https://example.com/runbook"
            val payload = """
                {
                  "data": {
                    "issue": {
                      "title": "서버 오류",
                      "culprit": "com.gerd.Foo in bar",
                      "project": { "slug": "gerd" }
                    },
                    "event": {
                      "level": "warning",
                      "environment": "production",
                      "release": "0123456789abcdef0123456789abcdef01234567",
                      "datetime": "2026-11-25T09:00:00.123456Z"
                    }
                  }
                }
            """.trimIndent().toByteArray()

            service.receive(payload, signatureOf(payload))

            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            val embed = captor.firstValue.embeds.single()
            assertThat(embed.title).isEqualTo("⚠️ 서버 오류")
            assertThat(embed.timestamp).isEqualTo("2026-11-25T09:00:00.123456Z")
            assertThat(embed.footer).isEqualTo(DiscordEmbedFooter("Sentry"))
            assertThat(embed.fields).contains(
                DiscordEmbedField("Release", "0123456", true),
                DiscordEmbedField("Culprit", "`com.gerd.Foo in bar`", false),
                DiscordEmbedField("Runbook", "[런북 열기](https://example.com/runbook)", false),
            )
        }

        @Test
        fun `긴 제목은 Discord 임베드 제한 길이로 자른다`() {
            val longTitle = "a".repeat(300)
            val payload = """
                { "data": { "issue": { "title": "$longTitle", "project": { "slug": "gerd" } }, "event": {} } }
            """.trimIndent().toByteArray()

            service.receive(payload, signatureOf(payload))

            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            assertThat(captor.firstValue.embeds.single().title).hasSize(256)
        }

        @Test
        fun `런북 링크가 필드 제한 길이를 넘으면 Runbook 필드만 생략한다`() {
            properties.runbookUrl = "https://example.com/" + "a".repeat(1_100)
            val payload = """
                { "data": { "issue": { "title": "서버 오류", "project": { "slug": "gerd" } }, "event": {} } }
            """.trimIndent().toByteArray()

            service.receive(payload, signatureOf(payload))

            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            val embed = captor.firstValue.embeds.single()
            assertThat(embed.fields.map { it.name }).containsExactly("Project", "Environment", "Level")
        }

        @Test
        fun `임베드 전체 글자 수가 Discord 제한을 넘지 않도록 설명을 줄인다`() {
            properties.runbookUrl = "https://example.com/" + "a".repeat(900)
            val payload = """
                {
                  "data": {
                    "issue": {
                      "title": "${"t".repeat(300)}",
                      "culprit": "${"c".repeat(2_000)}",
                      "project": { "slug": "gerd" }
                    },
                    "event": {
                      "message": "${"m".repeat(5_000)}",
                      "level": "error",
                      "environment": "production",
                      "release": "${"r".repeat(200)}"
                    }
                  }
                }
            """.trimIndent().toByteArray()

            service.receive(payload, signatureOf(payload))

            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            val embed = captor.firstValue.embeds.single()
            val total = embed.title.length + embed.description.length + embed.footer!!.text.length +
                embed.fields.sumOf { it.name.length + it.value.length }
            assertThat(total).isLessThanOrEqualTo(6_000)
            assertThat(embed.description).isNotEmpty()
        }

        @Test
        fun `프로젝트, 환경, 레벨 값이 매우 길어도 임베드 전체가 제한을 넘지 않는다`() {
            val payload = """
                {
                  "data": {
                    "issue": { "title": "서버 오류", "project": { "slug": "${"p".repeat(7_000)}" } },
                    "event": {
                      "message": "${"m".repeat(5_000)}",
                      "level": "${"l".repeat(7_000)}",
                      "environment": "${"e".repeat(7_000)}"
                    }
                  }
                }
            """.trimIndent().toByteArray()

            service.receive(payload, signatureOf(payload))

            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            val embed = captor.firstValue.embeds.single()
            val total = embed.title.length + embed.description.length + embed.footer!!.text.length +
                embed.fields.sumOf { it.name.length + it.value.length }
            assertThat(total).isLessThanOrEqualTo(6_000)
            assertThat(embed.fields).allMatch { it.value.length <= 1_024 }
            assertThat(embed.description).isNotEmpty()
        }

        @Test
        fun `알림 룰 액션 형식이면 event의 title과 web_url 및 url의 프로젝트명을 사용한다`() {
            val payload = """
                {
                  "action": "triggered",
                  "data": {
                    "event": {
                      "title": "GeneralException: Apple 로그인 처리 중 일시적인 오류가 발생했습니다.",
                      "web_url": "https://org.sentry.io/issues/9/events/abc/",
                      "url": "https://sentry.io/api/0/projects/org/java-spring-boot/events/abc/",
                      "level": "fatal",
                      "environment": "production"
                    }
                  }
                }
            """.trimIndent().toByteArray()

            service.receive(payload, signatureOf(payload))

            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            val embed = captor.firstValue.embeds.single()
            assertThat(embed.title).contains("GeneralException: Apple 로그인 처리 중 일시적인 오류가 발생했습니다.")
            assertThat(embed.url).isEqualTo("https://org.sentry.io/issues/9/events/abc/")
            assertThat(embed.fields).contains(
                DiscordEmbedField("Project", "java-spring-boot", true),
                DiscordEmbedField("Environment", "production", true),
                DiscordEmbedField("Level", "fatal", true),
            )
        }

        @Test
        fun `priority와 발동한 룰 이름이 있으면 Priority, Rule 필드로 표시한다`() {
            val payload = """
                {
                  "data": {
                    "triggered_rule": "Notify via CAN-I-EAT-It Discord Alert",
                    "event": { "title": "서버 오류", "priority": "high", "environment": "production" }
                  }
                }
            """.trimIndent().toByteArray()

            service.receive(payload, signatureOf(payload))

            val captor = argumentCaptor<DiscordWebhookMessage>()
            verify(discordWebhookClient).send(eq(properties.discordWebhookUrl), captor.capture())
            assertThat(captor.firstValue.embeds.single().fields).contains(
                DiscordEmbedField("Priority", "high", true),
                DiscordEmbedField("Rule", "Notify via CAN-I-EAT-It Discord Alert", true),
            )
        }

        @Test
        fun `서명이 다르면 Discord로 전달하지 않는다`() {
            val payload = "{}".toByteArray()

            val accepted = service.receive(payload, "invalid")

            assertThat(accepted).isFalse()
            verify(discordWebhookClient, never()).send(any(), any())
        }
    }

    private fun signatureOf(payload: ByteArray): String =
        Mac.getInstance("HmacSHA256")
            .apply { init(SecretKeySpec(properties.secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256")) }
            .doFinal(payload)
            .joinToString("") { "%02x".format(it) }
}
