package com.gerd.domain.food.entity.enums

// 음식-트리거 연결의 검수 상태 — AUTO는 재료·이름 규칙으로 자동 생성되어 검수 대기
enum class TriggerReviewStatus {
    REVIEWED,
    AUTO,
}
