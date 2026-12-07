package com.gerd.domain.judgment.dto.enums

// 점수 그대로 쓰면 캐시 키가 매번 바뀌므로 3구간으로 묶음
enum class SymptomSensitivity {
    LOW,
    MEDIUM,
    HIGH,
    ;

    companion object {
        private const val MEDIUM_FROM = 0.33
        private const val HIGH_FROM = 0.66

        fun fromScore(score: Double): SymptomSensitivity =
            when {
                score < MEDIUM_FROM -> LOW
                score < HIGH_FROM -> MEDIUM
                else -> HIGH
            }
    }
}
