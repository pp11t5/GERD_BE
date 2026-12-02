package com.gerd.domain.recommendation.engine

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class UserRiskProfileTest {
    private val now = Instant.parse("2026-11-29T00:00:00Z")
    private val config = EngineConfig()

    private fun meal(
        state: MealState?,
        daysAgo: Long = 1,
        triggers: Set<String> = setOf("spicy"),
        attributes: Set<String> = emptySet(),
    ) = RecordedFood(1, FoodFeatures("soup", attributes, triggers), now.minus(daysAgo, ChronoUnit.DAYS), state)

    private fun build(
        records: List<RecordedFood> = emptyList(),
        symptoms: List<SymptomSignal> = emptyList(),
        user: UserSignals = UserSignals(),
    ) = UserRiskProfile.build(user, records, symptoms, now, config)

    @Test
    fun `기록이 없으면 모든 차원이 일반 값이고 민감도는 0이다`() {
        val profile = build()

        assertThat(profile.weight("spicy")).isEqualTo(config.generalRiskWeight)
        assertThat(profile.sensitivity).isEqualTo(0.0)
    }

    @Test
    fun `등록한 트리거는 등록 값에서 시작한다`() {
        val profile = build(user = UserSignals(triggerTags = setOf("spicy")))

        assertThat(profile.weight("spicy")).isEqualTo(config.registeredTriggerWeight)
        assertThat(profile.weight("caffeine")).isEqualTo(config.generalRiskWeight)
    }

    @Test
    fun `불편했던 기록이 있는 차원은 값이 오르고 편안했던 기록이 있으면 내린다`() {
        val worse = build(listOf(meal(MealState.UNCOMFORTABLE))).weight("spicy")
        val better = build(listOf(meal(MealState.COMFORTABLE))).weight("spicy")

        assertThat(worse).isGreaterThan(config.generalRiskWeight)
        assertThat(better).isLessThan(config.generalRiskWeight)
    }

    @Test
    fun `영양 속성도 위험 차원으로 읽는다`() {
        val features = FoodFeatures("soup", setOf("nutrient:high_satfat", "ingredient:쌀"), setOf("spicy"))

        assertThat(features.riskDimensions(config)).containsExactlyInAnyOrder("spicy", "saturated_fat")
    }

    @Test
    fun `최근 증상이 있으면 민감도가 오르고 일반 값이 커진다`() {
        val symptoms = (1..5).map { SymptomSignal(SymptomLevel.SEVERE, now.minus(it.toLong(), ChronoUnit.HOURS)) }
        val profile = build(symptoms = symptoms)

        assertThat(profile.sensitivity).isCloseTo(1.0, within(1e-9))
        assertThat(profile.weight("spicy")).isCloseTo(config.generalRiskWeight * (1 + config.sensitivityBoost), within(1e-9))
    }

    @Test
    fun `조회 기간 밖 기록은 반영하지 않는다`() {
        val profile = build(listOf(meal(MealState.UNCOMFORTABLE, daysAgo = 90)))

        assertThat(profile.weight("spicy")).isEqualTo(config.generalRiskWeight)
    }

    @Test
    fun `여러 차원의 위험은 더하되 1을 넘지 않는다`() {
        val profile = build(user = UserSignals(triggerTags = setOf("spicy", "caffeine", "fried_fatty")))

        assertThat(profile.risk(setOf("spicy"))).isEqualTo(config.registeredTriggerWeight)
        assertThat(profile.risk(setOf("spicy", "caffeine", "fried_fatty"))).isEqualTo(1.0)
    }

    private fun weightAfterMealAtSameAge(
        state: MealState,
        nowIso: String,
        mealIso: String,
    ): Double {
        val at = Instant.parse(nowIso)
        val record = RecordedFood(1, FoodFeatures("soup", emptySet(), setOf("spicy")), Instant.parse(mealIso), state)
        return UserRiskProfile.build(UserSignals(), listOf(record), emptyList(), at, config).weight("spicy")
    }

    @Test
    fun `야식 뒤 불편했던 기록은 낮에 먹은 같은 기록보다 위험을 덜 올린다`() {
        val late = weightAfterMealAtSameAge(MealState.UNCOMFORTABLE, "2026-11-29T14:00:00Z", "2026-11-28T14:00:00Z")
        val day = weightAfterMealAtSameAge(MealState.UNCOMFORTABLE, "2026-11-29T03:00:00Z", "2026-11-28T03:00:00Z")
        val base = config.generalRiskWeight * (1 - 1.0 / 11)

        assertThat(late - base).isCloseTo((day - base) * config.lateNightEvidenceDiscount, within(1e-9))
        assertThat(late).isGreaterThan(base)
    }

    @Test
    fun `야식 뒤 편안했던 기록은 낮과 같이 위험을 내린다`() {
        val late = weightAfterMealAtSameAge(MealState.COMFORTABLE, "2026-11-29T14:00:00Z", "2026-11-28T14:00:00Z")
        val day = weightAfterMealAtSameAge(MealState.COMFORTABLE, "2026-11-29T03:00:00Z", "2026-11-28T03:00:00Z")

        assertThat(late).isCloseTo(day, within(1e-9))
    }
}
