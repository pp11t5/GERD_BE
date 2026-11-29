package com.gerd.domain.recommendation.engine

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class TriggerSuggesterTest {
    private val suggester = TriggerSuggester()
    private val now = Instant.parse("2026-11-29T00:00:00Z")

    private fun record(
        id: Long,
        state: MealState?,
        triggers: Set<String>,
        daysAgo: Long = 1,
    ) = RecordedFood(id, FoodFeatures(triggerTags = triggers), now.minus(daysAgo, ChronoUnit.DAYS), state)

    private fun suggest(
        records: List<RecordedFood>,
        registered: Set<String> = emptySet(),
        config: EngineConfig = EngineConfig(),
    ) = suggester.suggest(UserSignals(triggerTags = registered), records, now, config)

    private fun uncomfortable(
        count: Int,
        trigger: String,
    ) = (1..count).map { record(it.toLong(), MealState.UNCOMFORTABLE, setOf(trigger)) }

    @Test
    fun `불편했던 기록이 기준 횟수 이상 쌓인 트리거를 제안한다`() {
        val result = suggest(uncomfortable(3, "spicy"))

        assertThat(result.map { it.code }).containsExactly("spicy")
        assertThat(result.single().uncomfortableCount).isEqualTo(3)
    }

    @Test
    fun `기준 횟수에 못 미치면 제안하지 않는다`() {
        assertThat(suggest(uncomfortable(2, "spicy"))).isEmpty()
    }

    @Test
    fun `이미 등록한 트리거는 제안하지 않는다`() {
        assertThat(suggest(uncomfortable(5, "spicy"), registered = setOf("spicy"))).isEmpty()
    }

    @Test
    fun `편하게 먹은 기록이 많아 불편 비율이 낮으면 제안하지 않는다`() {
        val comfortable = (10..16).map { record(it.toLong(), MealState.COMFORTABLE, setOf("spicy")) }

        assertThat(suggest(uncomfortable(3, "spicy") + comfortable)).isEmpty()
    }

    @Test
    fun `상태가 없는 기록과 기간 밖 기록은 세지 않는다`() {
        val noState = (10..14).map { record(it.toLong(), null, setOf("spicy")) }
        val old = (20..24).map { record(it.toLong(), MealState.UNCOMFORTABLE, setOf("spicy"), daysAgo = 90) }

        assertThat(suggest(noState + old)).isEmpty()
    }

    @Test
    fun `불편 횟수가 많은 트리거부터 정렬한다`() {
        val records = uncomfortable(3, "spicy") + (10..14).map { record(it.toLong(), MealState.UNCOMFORTABLE, setOf("caffeine")) }

        assertThat(suggest(records).map { it.code }).containsExactly("caffeine", "spicy")
    }

    @Test
    fun `기준 횟수는 설정으로 바꿀 수 있다`() {
        val result = suggest(uncomfortable(2, "spicy"), config = EngineConfig(suggestMinCount = 2))

        assertThat(result.map { it.code }).containsExactly("spicy")
    }
}
