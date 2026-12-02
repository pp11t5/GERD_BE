package com.gerd.domain.judgment.dto

import com.gerd.domain.judgment.dto.enums.SymptomSensitivity
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SymptomSensitivityTest {
    @Test
    fun `점수를 세 구간으로 나눈다`() {
        assertThat(SymptomSensitivity.fromScore(0.0)).isEqualTo(SymptomSensitivity.LOW)
        assertThat(SymptomSensitivity.fromScore(0.32)).isEqualTo(SymptomSensitivity.LOW)
        assertThat(SymptomSensitivity.fromScore(0.33)).isEqualTo(SymptomSensitivity.MEDIUM)
        assertThat(SymptomSensitivity.fromScore(0.65)).isEqualTo(SymptomSensitivity.MEDIUM)
        assertThat(SymptomSensitivity.fromScore(0.66)).isEqualTo(SymptomSensitivity.HIGH)
        assertThat(SymptomSensitivity.fromScore(1.0)).isEqualTo(SymptomSensitivity.HIGH)
    }
}
