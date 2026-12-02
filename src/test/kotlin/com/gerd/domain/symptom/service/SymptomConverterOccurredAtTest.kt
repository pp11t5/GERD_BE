package com.gerd.domain.symptom.service

import com.gerd.global.apiPayload.GeneralException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

class SymptomConverterOccurredAtTest {
    private val converter = SymptomConverter(ObjectMapper())

    @Test
    fun `UTC로 들어온 시각은 서울 시각으로 변환해 저장한다`() {
        val result = converter.parseOccurredAt("2026-11-22T03:00:00Z")

        assertThat(result).isEqualTo(LocalDateTime.of(2026, 11, 22, 12, 0))
    }

    @Test
    fun `같은 시각을 Z와 +09 00으로 보내도 동일하게 저장한다`() {
        val utc = converter.parseOccurredAt("2026-11-22T03:00:00Z")
        val seoul = converter.parseOccurredAt("2026-11-22T12:00:00+09:00")

        assertThat(utc).isEqualTo(seoul)
    }

    @Test
    fun `다른 offset으로 보낸 같은 시각도 동일하게 저장한다`() {
        val minusFive = converter.parseOccurredAt("2026-11-21T22:00:00-05:00")
        val seoul = converter.parseOccurredAt("2026-11-22T12:00:00+09:00")

        assertThat(minusFive).isEqualTo(seoul)
    }

    @Test
    fun `형식이 잘못된 값은 예외를 던진다`() {
        assertThatThrownBy { converter.parseOccurredAt("2026-11-22 12:00") }
            .isInstanceOf(GeneralException::class.java)
    }
}
