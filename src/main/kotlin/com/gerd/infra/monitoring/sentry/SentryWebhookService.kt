package com.gerd.infra.monitoring.sentry

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val log = KotlinLogging.logger {}

@Service
class SentryWebhookService(
    private val sentryWebhookProperties: SentryWebhookProperties,
    private val discordWebhookClient: DiscordWebhookClient,
    private val objectMapper: ObjectMapper,
) {

    fun receive(payload: ByteArray, signature: String?): Boolean {
        if (!isValidSignature(payload, signature)) {
            log.warn { "Rejected Sentry webhook with an invalid signature" }
            return false
        }

        val root = runCatching { objectMapper.readTree(payload) }
            .getOrElse {
                log.warn(it) { "Rejected Sentry webhook with an invalid JSON payload" }
                return true
            }
        val data = root.path("data")
        val issue = data.path("issue")
        val event = data.path("event")
        val title = issue.path("title").asText(null)?.takeIf(String::isNotBlank)
            ?: event.path("title").asText(null)?.takeIf(String::isNotBlank)
            ?: DEFAULT_TITLE
        val description = event.path("message").asText(null)?.takeIf(String::isNotBlank)
            ?: issue.path("culprit").asText(null)?.takeIf(String::isNotBlank)
            ?: event.path("culprit").asText(null)?.takeIf(String::isNotBlank)
            ?: title
        val issueUrl = issue.path("web_url").asText(null)
            ?: issue.path("permalink").asText(null)
            ?: event.path("web_url").asText(null)
            ?: event.path("issue_url").asText(null)
        val projectName = extractProjectName(data, issue, event)
        val level = event.path("level").asText("error")
        val environment = extractEnvironment(event)
        val culprit = issue.path("culprit").asText(event.path("culprit").asText(""))
        val fields = mutableListOf(
            DiscordEmbedField(name = "Project", value = projectName.take(MAX_TAG_FIELD_LENGTH), inline = true),
            DiscordEmbedField(name = "Environment", value = environment.take(MAX_TAG_FIELD_LENGTH), inline = true),
            DiscordEmbedField(name = "Level", value = level.take(MAX_TAG_FIELD_LENGTH), inline = true),
        )
        extractRelease(event)?.let { fields += DiscordEmbedField(name = "Release", value = it, inline = true) }
        extractPriority(issue, event)?.let { fields += DiscordEmbedField(name = "Priority", value = it, inline = true) }
        data.path("triggered_rule").asText(null)?.takeIf(String::isNotBlank)
            ?.let { fields += DiscordEmbedField(name = "Rule", value = it.take(MAX_TAG_FIELD_LENGTH), inline = true) }
        if (culprit.isNotBlank()) {
            fields += DiscordEmbedField(name = "Culprit", value = "`${culprit.take(MAX_CULPRIT_LENGTH)}`", inline = false)
        }
        sentryWebhookProperties.runbookUrl.takeIf(String::isNotBlank)
            ?.let { "[런북 열기]($it)" }
            ?.takeIf { it.length <= MAX_FIELD_VALUE_LENGTH }
            ?.let { fields += DiscordEmbedField(name = "Runbook", value = it, inline = false) }

        val embedTitle = "${levelEmoji(level)} $title".take(MAX_TITLE_LENGTH)
        val fixedLength = embedTitle.length + FOOTER_TEXT.length +
            fields.sumOf { it.name.length + it.value.length }
        val descriptionBudget = (MAX_EMBED_TOTAL_LENGTH - fixedLength)
            .coerceIn(0, MAX_DESCRIPTION_LENGTH)

        discordWebhookClient.send(
            sentryWebhookProperties.discordWebhookUrl,
            DiscordWebhookMessage(
                embeds = listOf(
                    DiscordEmbed(
                        title = embedTitle,
                        description = description.take(descriptionBudget),
                        url = issueUrl,
                        color = levelColor(level),
                        fields = fields,
                        timestamp = parseTimestamp(event.path("datetime").asText(null)),
                        footer = DiscordEmbedFooter(text = FOOTER_TEXT),
                    ),
                ),
            ),
        )
        return true
    }

    private fun levelEmoji(level: String): String = when (level.lowercase()) {
        "fatal" -> "💀"
        "warning" -> "⚠️"
        "info", "debug" -> "ℹ️"
        else -> "🚨"
    }

    private fun levelColor(level: String): Int = when (level.lowercase()) {
        "fatal" -> FATAL_COLOR
        "warning" -> WARNING_COLOR
        "info", "debug" -> INFO_COLOR
        else -> ERROR_COLOR
    }

    private fun extractRelease(event: JsonNode): String? =
        event.path("release").takeIf(JsonNode::isString)
            ?.asText()
            ?.takeIf(String::isNotBlank)
            ?.let { if (it.length == GIT_SHA_LENGTH && it.all { c -> c in HEX_DIGITS }) it.take(SHORT_SHA_LENGTH) else it }
            ?.take(MAX_RELEASE_LENGTH)

    private fun parseTimestamp(value: String?): String? =
        value?.let { runCatching { Instant.parse(it).toString() }.getOrNull() }

    private fun extractPriority(issue: JsonNode, event: JsonNode): String? =
        listOf(issue.path("priority"), event.path("priority"))
            .firstOrNull { it.isString && it.asText().isNotBlank() }
            ?.asText()
            ?.take(MAX_TAG_FIELD_LENGTH)

    private fun extractProjectName(data: JsonNode, issue: JsonNode, event: JsonNode): String {
        val project = issue.path("project").takeIf { !it.isMissingNode }
            ?: data.path("project")
        project.path("slug").asText(null)?.takeIf(String::isNotBlank)?.let { return it }
        project.path("name").asText(null)?.takeIf(String::isNotBlank)?.let { return it }

        PROJECT_IN_EVENT_URL.find(event.path("url").asText(""))
            ?.groupValues?.get(1)
            ?.let { return it }

        return UNKNOWN_PROJECT
    }

    private fun extractEnvironment(event: JsonNode): String {
        event.path("environment").asText(null)?.takeIf(String::isNotBlank)?.let { return it }

        val tags = event.path("tags")
        tags.path("environment").asText(null)?.takeIf(String::isNotBlank)?.let { return it }

        tags.firstOrNull { tag ->
            tag.path("key").asText() == ENVIRONMENT_TAG || tag.path(0).asText() == ENVIRONMENT_TAG
        }?.let { tag ->
            tag.path("value").asText(null)?.takeIf(String::isNotBlank)
                ?: tag.path(1).asText(null)?.takeIf(String::isNotBlank)
        }?.let { return it }

        return UNKNOWN_ENVIRONMENT
    }

    private fun isValidSignature(payload: ByteArray, signature: String?): Boolean {
        if (sentryWebhookProperties.secret.isBlank() || signature.isNullOrBlank()) return false

        val expectedSignature = Mac.getInstance(HMAC_SHA256)
            .apply {
                init(SecretKeySpec(sentryWebhookProperties.secret.toByteArray(StandardCharsets.UTF_8), HMAC_SHA256))
            }
            .doFinal(payload)

        return MessageDigest.isEqual(expectedSignature, signature.hexToBytesOrNull())
    }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length != SHA256_HEX_LENGTH || any { it !in HEX_DIGITS }) return null
        return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    companion object {
        private const val HMAC_SHA256 = "HmacSHA256"
        private const val SHA256_HEX_LENGTH = 64
        private const val HEX_DIGITS = "0123456789abcdefABCDEF"
        private const val MAX_TITLE_LENGTH = 256
        private const val MAX_DESCRIPTION_LENGTH = 4_000
        private const val MAX_FIELD_VALUE_LENGTH = 1_024
        private const val MAX_TAG_FIELD_LENGTH = 100
        private const val MAX_EMBED_TOTAL_LENGTH = 6_000
        private const val FOOTER_TEXT = "Sentry"
        private const val MAX_CULPRIT_LENGTH = 900
        private const val MAX_RELEASE_LENGTH = 100
        private const val GIT_SHA_LENGTH = 40
        private const val SHORT_SHA_LENGTH = 7
        private const val ENVIRONMENT_TAG = "environment"
        private const val UNKNOWN_ENVIRONMENT = "unknown"
        private const val UNKNOWN_PROJECT = "unknown"
        private const val DEFAULT_TITLE = "Sentry Alert"
        private val PROJECT_IN_EVENT_URL = Regex("/projects/[^/]+/([^/]+)/events/")
        private const val ERROR_COLOR = 15_158_332
        private const val FATAL_COLOR = 10_036_732
        private const val WARNING_COLOR = 15_965_202
        private const val INFO_COLOR = 3_447_003
    }
}
