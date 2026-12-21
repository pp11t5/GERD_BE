package com.gerd.domain.inquiry.listener

import com.gerd.domain.inquiry.entity.InquiryType
import com.gerd.domain.inquiry.event.InquirySubmittedEvent
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class InquiryDiscordMessageFactoryTest {
    private fun event(
        type: InquiryType = InquiryType.BUG,
        content: String = "앱이 멈춥니다",
        email: String? = "me@test.com",
        imageCount: Int = 2,
    ) = InquirySubmittedEvent(inquiryId = 7L, type = type, content = content, email = email, imageCount = imageCount)

    private fun embedOf(
        event: InquirySubmittedEvent,
        baseUrl: String = "https://admin.test",
    ) = InquiryDiscordMessageFactory.create(event, baseUrl).embeds.single()

    @Test
    fun `문의 종류별로 제목과 색이 다르다`() {
        val titles = InquiryType.entries.map { embedOf(event(type = it)).title }
        val colors = InquiryType.entries.map { embedOf(event(type = it)).color }

        assertThat(titles.toSet()).hasSize(3)
        assertThat(colors.toSet()).hasSize(3)
        assertThat(embedOf(event(type = InquiryType.BUG)).title).contains("오류")
    }

    @Test
    fun `내용은 200자까지만 싣고 넘으면 말줄임표를 붙인다`() {
        val long = "가".repeat(250)

        assertThat(embedOf(event(content = long)).description).isEqualTo("가".repeat(200) + "…")
        assertThat(embedOf(event(content = "짧은 내용")).description).isEqualTo("짧은 내용")
    }

    @Test
    fun `이모지 중간에서 내용을 자르지 않는다`() {
        val content = "가".repeat(199) + "😀" + "나".repeat(50)

        assertThat(embedOf(event(content = content)).description).isEqualTo("가".repeat(199) + "…")
    }

    @Test
    fun `이메일과 사진 개수를 필드로 보여 주고 이메일이 없으면 대시로 표시한다`() {
        val withEmail = embedOf(event(email = "me@test.com", imageCount = 2)).fields.associate { it.name to it.value }
        val withoutEmail = embedOf(event(email = null, imageCount = 0)).fields.associate { it.name to it.value }

        assertThat(withEmail["이메일"]).isEqualTo("me@test.com")
        assertThat(withEmail["사진"]).isEqualTo("2장")
        assertThat(withoutEmail["이메일"]).isEqualTo("-")
        assertThat(withoutEmail["사진"]).isEqualTo("없음")

        val blankEmail = embedOf(event(email = "   ")).fields.associate { it.name to it.value }
        assertThat(blankEmail["이메일"]).isEqualTo("-")
    }

    @Test
    fun `어드민 주소가 있으면 상세 화면 링크를 붙이고 끝의 슬래시는 정리한다`() {
        assertThat(embedOf(event(), "https://admin.test").url)
            .isEqualTo("https://admin.test/admin/backoffice/inquiries/7")
        assertThat(embedOf(event(), "https://admin.test/").url)
            .isEqualTo("https://admin.test/admin/backoffice/inquiries/7")
    }

    @Test
    fun `어드민 주소가 비어 있으면 링크를 붙이지 않는다`() {
        assertThat(embedOf(event(), "").url).isNull()
    }
}
