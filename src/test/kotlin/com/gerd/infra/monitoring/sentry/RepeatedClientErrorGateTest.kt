package com.gerd.infra.monitoring.sentry

import com.gerd.global.apiPayload.GeneralException
import com.gerd.global.apiPayload.code.CommonErrorCode
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class RepeatedClientErrorGateTest {
    private var now = 0L
    private lateinit var gate: RepeatedClientErrorGate

    @BeforeEach
    fun setUp() {
        now = 0L
        gate = RepeatedClientErrorGate(threshold = 10, windowMillis = 300_000L, clock = { now })
    }

    private fun eventOf(
        throwable: Throwable,
        transaction: String = "POST /api/v1/onboarding",
    ): SentryEvent = SentryEvent(throwable).apply { this.transaction = transaction }

    private fun badRequest() = GeneralException(CommonErrorCode.INVALID_REQUEST)

    @Nested
    inner class `filter` {
        @Test
        fun `임계치 미만이면 전송하지 않는다`() {
            repeat(9) { assertThat(gate.filter(eventOf(badRequest()))).isNull() }
        }

        @Test
        fun `같은 키가 임계치에 도달하면 WARNING 레벨과 태그를 붙여 전송한다`() {
            repeat(9) { gate.filter(eventOf(badRequest())) }

            val passed = gate.filter(eventOf(badRequest()))

            assertThat(passed).isNotNull
            assertThat(passed!!.level).isEqualTo(SentryLevel.WARNING)
            assertThat(passed.getTag(RepeatedClientErrorGate.CLIENT_ERROR_TAG)).isEqualTo("true")
            assertThat(passed.getTag(RepeatedClientErrorGate.CLIENT_ERROR_COUNT_TAG)).isEqualTo("10 in 300s")
        }

        @Test
        fun `같은 윈도우에서 임계치를 넘은 이후에는 다시 전송하지 않는다`() {
            repeat(10) { gate.filter(eventOf(badRequest())) }

            assertThat(gate.filter(eventOf(badRequest()))).isNull()
        }

        @Test
        fun `윈도우가 지나면 카운트를 다시 시작해 임계치에 도달하면 또 전송한다`() {
            repeat(10) { gate.filter(eventOf(badRequest())) }
            now = 300_000L

            repeat(9) { assertThat(gate.filter(eventOf(badRequest()))).isNull() }
            assertThat(gate.filter(eventOf(badRequest()))).isNotNull
        }

        @Test
        fun `예외 종류나 요청 경로가 다르면 따로 센다`() {
            repeat(9) { gate.filter(eventOf(badRequest())) }

            assertThat(gate.filter(eventOf(badRequest(), transaction = "GET /api/v1/other"))).isNull()
            assertThat(gate.filter(eventOf(GeneralException(CommonErrorCode.NOT_FOUND)))).isNull()
        }

        @Test
        fun `401은 반복되어도 전송하지 않는다`() {
            val unauthorized = GeneralException(CommonErrorCode.UNAUTHORIZED)

            repeat(30) { assertThat(gate.filter(eventOf(unauthorized))).isNull() }
        }
    }
}
