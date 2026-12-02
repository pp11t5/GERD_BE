package com.gerd.domain.recommendation.engine

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class RecommendationEngineTest {
    private val engine = RecommendationEngine()
    private val now = Instant.parse("2026-11-29T00:00:00Z")

    private fun record(
        id: Long,
        category: String? = null,
        attributes: Set<String> = emptySet(),
        daysAgo: Long = 1,
        state: MealState? = null,
        triggers: Set<String> = emptySet(),
    ) = RecordedFood(
        foodId = id,
        features = FoodFeatures(categoryCode = category, attributes = attributes, triggerTags = triggers),
        recordedAt = now.minus(daysAgo, ChronoUnit.DAYS),
        state = state,
    )

    private fun candidate(
        id: Long,
        category: String? = null,
        attributes: Set<String> = emptySet(),
        triggers: Set<String> = emptySet(),
        allergens: Set<String> = emptySet(),
    ) = CandidateFood(id, FoodFeatures(category, attributes, triggers, allergens))

    private fun recommend(
        records: List<RecordedFood>,
        candidates: List<CandidateFood>,
        user: UserSignals = UserSignals(),
        config: EngineConfig = EngineConfig(),
    ) = engine.recommend(RecommendationInput(user, records, candidates, now, config))

    @Nested
    inner class ProfileStatus {
        @Test
        fun `기록이 없으면 NO_RECORD이고 정보가 없는 후보만 있으면 추천이 비어 있다`() {
            val result = recommend(emptyList(), listOf(candidate(1, "rice")))

            assertThat(result.profileStatus).isEqualTo(RecommendationProfileStatus.NO_RECORD)
            assertThat(result.recommendations).isEmpty()
        }

        @Test
        fun `조회 기간 밖의 기록만 있으면 NO_RECORD`() {
            val result = recommend(listOf(record(1, "rice", daysAgo = 61)), listOf(candidate(2, "rice")))

            assertThat(result.profileStatus).isEqualTo(RecommendationProfileStatus.NO_RECORD)
        }

        @Test
        fun `식후 상태가 없는 기록만 있으면 NO_STATE`() {
            val result = recommend(listOf(record(1, "rice")), listOf(candidate(2, "rice")))

            assertThat(result.profileStatus).isEqualTo(RecommendationProfileStatus.NO_STATE)
        }

        @Test
        fun `식후 상태가 있는 기록이 하나라도 있으면 PERSONALIZED`() {
            val result = recommend(listOf(record(1, "rice", state = MealState.COMFORTABLE)), listOf(candidate(2, "rice")))

            assertThat(result.profileStatus).isEqualTo(RecommendationProfileStatus.PERSONALIZED)
        }

        @Test
        fun `프로필이 비어 있어도 식후 상태가 있으면 PERSONALIZED`() {
            val result = recommend(listOf(record(1, state = MealState.COMFORTABLE)), listOf(candidate(2, "rice")))

            assertThat(result.profileStatus).isEqualTo(RecommendationProfileStatus.PERSONALIZED)
        }
    }

    @Nested
    inner class CandidateSelection {
        @Test
        fun `이미 기록한 음식은 추천하지 않는다`() {
            val result = recommend(listOf(record(1, "rice")), listOf(candidate(1, "rice"), candidate(2, "rice")))

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }

        @Test
        fun `유사도가 0인 후보는 제외한다`() {
            val result = recommend(listOf(record(1, "rice")), listOf(candidate(2, "dessert")))

            assertThat(result.recommendations).isEmpty()
        }

        @Test
        fun `최대 limit개만 추천하고 순위는 1부터 매긴다`() {
            val candidates = (2L..10L).map { candidate(it, "rice") }

            val result = recommend(listOf(record(1, "rice")), candidates)

            assertThat(result.recommendations).hasSize(4)
            assertThat(result.recommendations.map { it.rank }).containsExactly(1, 2, 3, 4)
        }

        @Test
        fun `유사 카테고리 가중치가 있으면 다른 카테고리도 후보가 된다`() {
            val config = EngineConfig(categorySimilarity = mapOf("rice" to mapOf("porridge" to 0.6)))

            val result = recommend(listOf(record(1, "rice")), listOf(candidate(2, "porridge")), config = config)

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
            assertThat(result.recommendations.single().reasonCodes).contains(ReasonCode.SIMILAR_CATEGORY)
        }

        @Test
        fun `카테고리가 달라도 공통 속성이 있으면 후보가 된다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = setOf("mild"))),
                    listOf(candidate(2, "grill", attributes = setOf("mild"))),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
            assertThat(result.recommendations.single().reasonCodes).contains(ReasonCode.SHARED_ATTRIBUTE)
        }
    }

    @Nested
    inner class Scoring {
        @Test
        fun `같은 카테고리 후보가 우선한다`() {
            val config = EngineConfig(categorySimilarity = mapOf("rice" to mapOf("porridge" to 0.6)))

            val result =
                recommend(listOf(record(1, "rice")), listOf(candidate(2, "porridge"), candidate(3, "rice")), config = config)

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L, 2L)
            assertThat(result.recommendations.first().reasonCodes).contains(ReasonCode.SAME_CATEGORY)
        }

        @Test
        fun `최근 기록의 취향이 오래된 기록보다 더 반영된다`() {
            val result =
                recommend(
                    listOf(record(1, "noodle", daysAgo = 40), record(2, "soup", daysAgo = 1)),
                    listOf(candidate(3, "noodle"), candidate(4, "soup")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(4L, 3L)
        }

        @Test
        fun `불편했던 음식과 비슷한 후보는 뒤로 밀린다`() {
            val result =
                recommend(
                    listOf(
                        record(1, "fried", state = MealState.UNCOMFORTABLE),
                        record(2, "soup", state = MealState.COMFORTABLE),
                    ),
                    listOf(candidate(3, "fried"), candidate(4, "soup")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(4L, 3L)
        }

        @Test
        fun `사용자 트리거와 겹치는 후보는 감점된다`() {
            val result =
                recommend(
                    records = listOf(record(1, "soup")),
                    candidates = listOf(candidate(2, "soup", triggers = setOf("spicy")), candidate(3, "soup")),
                    user = UserSignals(triggerTags = setOf("spicy")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L, 2L)
        }

        @Test
        fun `속성 정보가 없는 후보는 감점된다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = setOf("mild"))),
                    listOf(candidate(2, "soup"), candidate(3, "soup", attributes = setOf("mild"))),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L, 2L)
        }
    }

    @Nested
    inner class ReasonCodes {
        @Test
        fun `7일 이내 기록과 가장 가까우면 RECENT_PREFERENCE가 붙는다`() {
            val result = recommend(listOf(record(1, "rice", daysAgo = 3)), listOf(candidate(2, "rice")))

            assertThat(result.recommendations.single().reasonCodes)
                .containsExactly(ReasonCode.SAME_CATEGORY, ReasonCode.RECENT_PREFERENCE)
        }

        @Test
        fun `7일보다 오래된 기록이면 RECENT_PREFERENCE가 붙지 않는다`() {
            val result = recommend(listOf(record(1, "rice", daysAgo = 20)), listOf(candidate(2, "rice")))

            assertThat(result.recommendations.single().reasonCodes).containsExactly(ReasonCode.SAME_CATEGORY)
        }

        @Test
        fun `순한 조리법 카테고리의 위험 요소 없는 후보에는 GENTLE_COOKING이 붙는다`() {
            val config = EngineConfig(gentleCategories = setOf("steam"))
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = setOf("mild"), daysAgo = 20)),
                    listOf(candidate(2, "steam", attributes = setOf("mild"))),
                    config = config,
                )

            assertThat(result.recommendations.single().reasonCodes).contains(ReasonCode.GENTLE_COOKING)
        }

        @Test
        fun `재료 정보가 있고 위험 요소가 없으면 LOW_RISK가 붙는다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = setOf("mild"), daysAgo = 20)),
                    listOf(candidate(2, "soup", attributes = setOf("mild"))),
                )

            assertThat(result.recommendations.single().reasonCodes).contains(ReasonCode.LOW_RISK)
        }

        @Test
        fun `재료 정보가 없으면 위험 요소가 비어 있어도 LOW_RISK를 붙이지 않는다`() {
            val result = recommend(listOf(record(1, "soup", daysAgo = 20)), listOf(candidate(2, "soup")))

            assertThat(result.recommendations.single().reasonCodes).doesNotContain(ReasonCode.LOW_RISK)
        }

        @Test
        fun `트리거가 있으면 LOW_RISK와 GENTLE_COOKING을 붙이지 않는다`() {
            val config = EngineConfig(gentleCategories = setOf("steam"))
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = setOf("mild"), daysAgo = 20)),
                    listOf(candidate(2, "steam", attributes = setOf("mild"), triggers = setOf("spicy"))),
                    config = config,
                )

            assertThat(result.recommendations.single().reasonCodes)
                .doesNotContain(ReasonCode.LOW_RISK, ReasonCode.GENTLE_COOKING)
        }
    }

    @Nested
    inner class IngredientAvoidance {
        private val pork = setOf("ingredient:pork")
        private val tofu = setOf("ingredient:tofu")

        @Test
        fun `불편했던 재료가 겹치면 같은 카테고리여도 제외한다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = pork, state = MealState.UNCOMFORTABLE)),
                    listOf(candidate(2, "soup", attributes = pork), candidate(3, "soup", attributes = tofu)),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L)
        }

        @Test
        fun `같은 카테고리라도 재료가 겹치지 않으면 계속 추천한다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = pork, state = MealState.UNCOMFORTABLE)),
                    listOf(candidate(2, "soup", attributes = tofu)),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }

        @Test
        fun `같은 재료를 편안하게 먹은 기록이 있으면 위험이 상쇄되어 남는다`() {
            val result =
                recommend(
                    listOf(
                        record(1, "soup", attributes = pork, state = MealState.UNCOMFORTABLE),
                        record(2, "noodle", attributes = pork, state = MealState.COMFORTABLE),
                    ),
                    listOf(candidate(3, "soup", attributes = pork)),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L)
        }

        @Test
        fun `재료 정보가 없으면 제외하지 않고 감점만 한다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = pork, state = MealState.UNCOMFORTABLE)),
                    listOf(candidate(2, "soup")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }
    }

    @Nested
    inner class GerdSafety {
        private val satFat = "nutrient:high_satfat"
        private val sodium = "nutrient:high_sodium"

        @Test
        fun `트리거만 겹치는 후보는 취향 유사도로 추천하지 않는다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", triggers = setOf("spicy"))),
                    listOf(candidate(2, "grill", triggers = setOf("spicy"))),
                )

            assertThat(result.recommendations).isEmpty()
        }

        @Test
        fun `트리거 태그가 둘 이상인 후보는 사용자 트리거가 없어도 제외한다`() {
            val result =
                recommend(
                    listOf(record(1, "rice")),
                    listOf(candidate(2, "rice", triggers = setOf("spicy", "fried_fatty")), candidate(3, "rice")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L)
        }

        @Test
        fun `고포화지방이면서 트리거가 있는 후보는 제외한다`() {
            val result =
                recommend(
                    listOf(record(1, "rice")),
                    listOf(
                        candidate(2, "rice", attributes = setOf(satFat), triggers = setOf("fried_fatty")),
                        candidate(3, "rice"),
                    ),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L)
        }

        @Test
        fun `트리거 하나만 있는 후보는 사용자 트리거가 없어도 감점된다`() {
            val result =
                recommend(
                    listOf(record(1, "rice")),
                    listOf(candidate(2, "rice", triggers = setOf("spicy")), candidate(3, "rice")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L, 2L)
        }

        @Test
        fun `제외 기준 위험 값을 설정으로 바꿀 수 있다`() {
            val result =
                recommend(
                    listOf(record(1, "rice")),
                    listOf(candidate(2, "rice", triggers = setOf("spicy", "fried_fatty"))),
                    config = EngineConfig(riskExcludeThreshold = 0.9),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }

        @Test
        fun `등록한 트리거는 기록이 없어도 일반 트리거보다 더 감점된다`() {
            val result =
                recommend(
                    records = listOf(record(1, "rice")),
                    candidates =
                        listOf(
                            candidate(2, "rice", triggers = setOf("fried_fatty")),
                            candidate(3, "rice", triggers = setOf("spicy")),
                        ),
                    user = UserSignals(triggerTags = setOf("spicy")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L, 3L)
        }

        @Test
        fun `영양 위험 속성만 있는 후보도 감점되지만 제외하지는 않는다`() {
            val result =
                recommend(
                    listOf(record(1, "rice")),
                    listOf(candidate(2, "rice", attributes = setOf(sodium)), candidate(3, "rice")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L, 2L)
        }
    }

    @Nested
    inner class RiskProfile {
        private val spicy = setOf("spicy")

        @Test
        fun `등록한 트리거로 불편했던 기록이 있으면 그 트리거 음식은 제외한다`() {
            val result =
                recommend(
                    records = listOf(record(1, "soup", state = MealState.UNCOMFORTABLE, triggers = spicy)),
                    candidates = listOf(candidate(2, "soup", triggers = spicy), candidate(3, "soup")),
                    user = UserSignals(triggerTags = spicy),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L)
        }

        @Test
        fun `등록한 트리거를 편안하게 먹은 기록이 쌓이면 감점이 줄어든다`() {
            val comfortable = (10L..12L).map { record(it, "soup", daysAgo = 1, state = MealState.COMFORTABLE, triggers = spicy) }

            val result =
                recommend(
                    records = comfortable,
                    candidates =
                        listOf(
                            candidate(2, "soup", triggers = setOf("fried_fatty")),
                            candidate(3, "soup", triggers = spicy),
                        ),
                    user = UserSignals(triggerTags = spicy),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L, 2L)
        }

        @Test
        fun `기록이 쌓이면 일반 위험 규칙이 약해진다`() {
            val comfortable = (10L..19L).map { record(it, "rice", state = MealState.COMFORTABLE) }

            val result =
                recommend(
                    records = comfortable,
                    candidates = listOf(candidate(2, "rice", triggers = setOf("spicy", "fried_fatty"))),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }

        @Test
        fun `불편했던 한 끼에 트리거가 여러 개면 원인을 나눠 가진다`() {
            val result =
                recommend(
                    records = listOf(record(1, "soup", state = MealState.UNCOMFORTABLE, triggers = setOf("spicy", "fried_fatty"))),
                    candidates = listOf(candidate(2, "soup", triggers = spicy)),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }
    }

    @Nested
    inner class Suitability {
        private val mild = setOf("mild")

        private fun scores(
            vararg candidates: CandidateFood,
            config: EngineConfig = EngineConfig(),
        ) = recommend(listOf(record(1, "soup", attributes = mild)), candidates.toList(), config = config)
            .recommendations
            .associate { it.foodId to it.score }

        @Test
        fun `위험 감점은 취향 점수에 비례해 곱해진다`() {
            val scores =
                scores(
                    candidate(2, "soup", attributes = mild),
                    candidate(3, "soup", attributes = mild, triggers = setOf("spicy")),
                )

            val expectedRatio = 1 - EngineConfig().riskPenalty * EngineConfig().generalRiskWeight
            assertThat(scores.getValue(3L)).isCloseTo(scores.getValue(2L) * expectedRatio, within(1e-9))
        }

        @Test
        fun `순한 조리법 가산은 취향 점수에 비례해 곱해진다`() {
            val config = EngineConfig(gentleCategories = setOf("steam"), gentleCookingBonus = 0.2)
            val scores = scores(candidate(2, "steam", attributes = mild), candidate(3, "grill", attributes = mild), config = config)

            assertThat(scores.getValue(2L)).isCloseTo(scores.getValue(3L) * (1.0 + config.gentleCookingBonus), within(1e-9))
        }

        @Test
        fun `취향 점수가 낮은 후보는 위험이 없어도 높은 후보를 앞지르지 못한다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = setOf("a", "b", "c"))),
                    listOf(
                        candidate(2, "soup", attributes = setOf("a", "b", "c"), triggers = setOf("spicy")),
                        candidate(3, "grill", attributes = setOf("a")),
                    ),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L, 3L)
        }
    }

    @Nested
    inner class MealSituation {
        private val mild = setOf("mild")
        private val satFat = "nutrient:high_satfat"
        private val sodium = "nutrient:high_sodium"
        private val fat = FoodFeatures("soup", mild + satFat)
        private val salty = FoodFeatures("soup", mild + sodium)

        private fun kst(
            hour: Int,
            minute: Int = 0,
        ): Instant = LocalDateTime.of(2026, 11, 29, hour, minute).atZone(ZoneId.of("Asia/Seoul")).toInstant()

        private fun ratio(
            risky: FoodFeatures,
            at: Instant,
        ): Double {
            val result =
                engine.recommend(
                    RecommendationInput(
                        user = UserSignals(),
                        recentRecords = listOf(RecordedFood(1, FoodFeatures("soup", mild), at.minus(1, ChronoUnit.DAYS))),
                        candidates =
                            listOf(
                                CandidateFood(2, FoodFeatures("soup", mild)),
                                CandidateFood(3, risky),
                            ),
                        now = at,
                    ),
                )
            val scores = result.recommendations.associate { it.foodId to it.score }
            return scores.getValue(3L) / scores.getValue(2L)
        }

        @Test
        fun `야식 시간대에는 지방 위험 음식의 감점이 커진다`() {
            assertThat(ratio(fat, kst(23))).isLessThan(ratio(fat, kst(12)))
        }

        @Test
        fun `튀김과 기름진 음식 트리거도 야식 시간대에 감점이 커진다`() {
            val fried = FoodFeatures("soup", mild, triggerTags = setOf("fried_fatty"))

            assertThat(ratio(fried, kst(23))).isLessThan(ratio(fried, kst(12)))
        }

        @Test
        fun `지방과 무관한 위험은 야식 시간대에도 같다`() {
            assertThat(ratio(salty, kst(23))).isCloseTo(ratio(salty, kst(12)), within(1e-9))
        }

        @Test
        fun `21시부터 새벽 5시 전까지가 야식 시간대다`() {
            val day = ratio(fat, kst(12))

            assertThat(ratio(fat, kst(21))).isLessThan(day)
            assertThat(ratio(fat, kst(4, 59))).isLessThan(day)
            assertThat(ratio(fat, kst(20, 59))).isCloseTo(day, within(1e-9))
            assertThat(ratio(fat, kst(5))).isCloseTo(day, within(1e-9))
        }
    }

    @Nested
    inner class SymptomSensitivity {
        private val mild = setOf("mild")
        private val plain = FoodFeatures("soup", mild)
        private val spicy = FoodFeatures("soup", mild, triggerTags = setOf("spicy"))

        private fun symptom(
            level: SymptomLevel,
            daysAgo: Long = 0,
            hoursAgo: Long = 1,
        ) = SymptomSignal(level, now.minus(daysAgo, ChronoUnit.DAYS).minus(hoursAgo, ChronoUnit.HOURS))

        private fun scores(symptoms: List<SymptomSignal>): Map<Long, Double> =
            engine
                .recommend(
                    RecommendationInput(
                        user = UserSignals(),
                        recentRecords = listOf(RecordedFood(1, plain, now.minus(1, ChronoUnit.DAYS))),
                        candidates = listOf(CandidateFood(2, plain), CandidateFood(3, spicy)),
                        now = now,
                        recentSymptoms = symptoms,
                    ),
                ).recommendations
                .associate { it.foodId to it.score }

        private fun ratio(symptoms: List<SymptomSignal>) = scores(symptoms).let { it.getValue(3L) / it.getValue(2L) }

        private val baseRatio = 1 - EngineConfig().riskPenalty * EngineConfig().generalRiskWeight

        @Test
        fun `증상 기록이 없으면 감점은 그대로다`() {
            assertThat(ratio(emptyList())).isCloseTo(baseRatio, within(1e-9))
        }

        @Test
        fun `최근 심각 증상이 있으면 위험 있는 음식의 감점이 커진다`() {
            assertThat(ratio(listOf(symptom(SymptomLevel.SEVERE)))).isLessThan(baseRatio)
        }

        @Test
        fun `위험이 없는 음식의 점수는 증상과 무관하다`() {
            val without = scores(emptyList()).getValue(2L)
            val with = scores(listOf(symptom(SymptomLevel.SEVERE))).getValue(2L)

            assertThat(with).isCloseTo(without, within(1e-9))
        }

        @Test
        fun `조회 기간보다 오래된 증상은 반영하지 않는다`() {
            assertThat(ratio(listOf(symptom(SymptomLevel.SEVERE, daysAgo = 20)))).isCloseTo(baseRatio, within(1e-9))
        }

        @Test
        fun `심각 증상이 불편 증상보다 크게 반영된다`() {
            val severe = ratio(listOf(symptom(SymptomLevel.SEVERE)))
            val uncomfortable = ratio(listOf(symptom(SymptomLevel.UNCOMFORTABLE)))

            assertThat(severe).isLessThan(uncomfortable)
            assertThat(uncomfortable).isLessThan(baseRatio)
        }

        @Test
        fun `오래된 증상일수록 덜 반영된다`() {
            val recent = ratio(listOf(symptom(SymptomLevel.SEVERE, daysAgo = 1)))
            val older = ratio(listOf(symptom(SymptomLevel.SEVERE, daysAgo = 10)))

            assertThat(recent).isLessThan(older)
        }

        @Test
        fun `편안하게 먹은 이력이 있어도 증상이 매우 잦으면 일반 위험이 다시 올라간다`() {
            fun ratioWith(symptoms: List<SymptomSignal>): Double {
                val scores =
                    engine
                        .recommend(
                            RecommendationInput(
                                user = UserSignals(),
                                recentRecords =
                                    listOf(1L, 3L, 6L).mapIndexed {
                                        i,
                                        d,
                                        ->
                                        RecordedFood(i + 1L, spicy, now.minus(d, ChronoUnit.DAYS), MealState.COMFORTABLE)
                                    },
                                candidates = listOf(CandidateFood(12, plain), CandidateFood(13, spicy)),
                                now = now,
                                recentSymptoms = symptoms,
                            ),
                        ).recommendations
                        .associate { it.foodId to it.score }
                return scores.getValue(13L) / scores.getValue(12L)
            }

            assertThat(ratioWith((1..5).map { symptom(SymptomLevel.SEVERE) })).isLessThan(ratioWith(emptyList()))
        }

        @Test
        fun `증상이 매우 잦으면 트리거 하나짜리 음식도 제외한다`() {
            val symptoms = (1..5).map { symptom(SymptomLevel.SEVERE) }

            assertThat(scores(symptoms).keys).containsExactly(2L)
        }
    }

    @Nested
    inner class GentleCooking {
        private val mild = setOf("mild")
        private val gentle = EngineConfig(gentleCategories = setOf("steam"), gentleCookingBonus = 0.2)

        @Test
        fun `순한 조리법 카테고리의 안전한 후보에 가산한다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = mild)),
                    listOf(candidate(2, "grill", attributes = mild), candidate(3, "steam", attributes = mild)),
                    config = gentle,
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L, 2L)
        }

        @Test
        fun `가산 대상 카테고리가 아니면 순서가 바뀌지 않는다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = mild)),
                    listOf(candidate(2, "grill", attributes = mild), candidate(3, "steam", attributes = mild)),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L, 3L)
        }

        @Test
        fun `순한 조리법이어도 트리거가 있으면 가산하지 않는다`() {
            val result =
                recommend(
                    listOf(record(1, "soup", attributes = mild)),
                    listOf(
                        candidate(2, "grill", attributes = mild),
                        candidate(3, "steam", attributes = mild, triggers = setOf("spicy")),
                    ),
                    config = gentle.copy(gentleCookingBonus = 1.0),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L, 3L)
        }
    }

    @Nested
    inner class Allergy {
        @Test
        fun `알레르기 사용자에게는 겹치거나 정보가 없는 후보를 제외한다`() {
            val result =
                recommend(
                    records = listOf(record(1, "noodle")),
                    candidates =
                        listOf(
                            candidate(2, "noodle", allergens = setOf("wheat")),
                            candidate(3, "noodle"),
                            candidate(4, "noodle", allergens = setOf("egg")),
                        ),
                    user = UserSignals(allergyTags = setOf("wheat")),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(4L)
        }

        @Test
        fun `알레르기가 없는 사용자는 알레르겐 정보가 없어도 후보가 된다`() {
            val result = recommend(listOf(record(1, "noodle")), listOf(candidate(2, "noodle")))

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }
    }

    @Nested
    inner class Diversity {
        @Test
        fun `한 카테고리는 기본적으로 최대 2개까지만 추천한다`() {
            val candidates =
                (2L..5L).map { candidate(it, "rice", setOf("a")) } +
                    candidate(6, "noodle", setOf("a")) +
                    candidate(7, "soup", setOf("a"))
            val config = EngineConfig(categorySimilarity = mapOf("rice" to mapOf("noodle" to 0.5, "soup" to 0.5)))

            val result = recommend(listOf(record(1, "rice", setOf("a"))), candidates, config = config)

            val categories = result.recommendations.map { r -> candidates.first { it.foodId == r.foodId }.features.categoryCode }
            assertThat(categories.count { it == "rice" }).isEqualTo(2)
            assertThat(result.recommendations).hasSize(4)
            assertThat(result.recommendations.map { it.rank }).containsExactly(1, 2, 3, 4)
        }

        @Test
        fun `위험으로 제외된 후보는 다양성 채우기로 되살아나지 않는다`() {
            val candidates =
                listOf(
                    candidate(2, "rice", setOf("a")),
                    candidate(3, "rice", setOf("a")),
                    candidate(4, "rice", setOf("a"), triggers = setOf("spicy", "fried")),
                )

            val result = recommend(listOf(record(1, "rice", setOf("a"))), candidates)

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L, 3L)
        }
    }

    @Nested
    inner class ColdStart {
        private val known = setOf("ingredient:쌀")

        private fun coldStart(
            candidates: List<CandidateFood>,
            user: UserSignals = UserSignals(),
        ) = recommend(emptyList(), candidates, user)

        @Test
        fun `기록이 없어도 정보가 있는 음식을 추천하고 상태는 NO_RECORD다`() {
            val result = coldStart(listOf(candidate(1, "soup", known)))

            assertThat(result.profileStatus).isEqualTo(RecommendationProfileStatus.NO_RECORD)
            assertThat(result.recommendations.map { it.foodId }).containsExactly(1L)
        }

        @Test
        fun `속성도 트리거 정보도 없는 음식은 추천하지 않는다`() {
            val result = coldStart(listOf(candidate(1, "soup"), candidate(2, "soup", known)))

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }

        @Test
        fun `알레르기가 겹치거나 알레르겐 정보가 없는 음식은 제외한다`() {
            val user = UserSignals(allergyTags = setOf("egg"))
            val result =
                coldStart(
                    listOf(
                        candidate(1, "soup", known, allergens = setOf("egg")),
                        candidate(2, "rice", known),
                        candidate(3, "noodle", known, allergens = setOf("milk")),
                    ),
                    user,
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L)
        }

        @Test
        fun `등록한 트리거와 겹치는 음식은 제외한다`() {
            val user = UserSignals(triggerTags = setOf("spicy"))
            val result =
                coldStart(
                    listOf(
                        candidate(1, "soup", known, triggers = setOf("spicy")),
                        candidate(2, "rice", known, triggers = setOf("caffeine")),
                    ),
                    user,
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }

        @Test
        fun `기본 위험이 제외 기준 이상이면 제외한다`() {
            val result =
                coldStart(
                    listOf(
                        candidate(1, "soup", known, triggers = setOf("spicy", "fried_fatty")),
                        candidate(2, "rice", known, triggers = setOf("spicy")),
                    ),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
        }

        @Test
        fun `순한 조리법과 위험 성분이 없는 음식을 먼저 보여 주고 이유를 붙인다`() {
            val result =
                coldStart(
                    listOf(
                        candidate(1, "soup", known, triggers = setOf("spicy")),
                        candidate(2, "soup", known),
                        candidate(3, "rice_porridge", known),
                    ),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(3L, 2L, 1L)
            assertThat(result.recommendations[0].reasonCodes).containsExactly(ReasonCode.GENTLE_COOKING)
            assertThat(result.recommendations[1].reasonCodes).containsExactly(ReasonCode.LOW_RISK)
            assertThat(result.recommendations[2].reasonCodes).isEmpty()
        }

        @Test
        fun `한 카테고리는 최대 2개까지만 보여 준다`() {
            val result =
                coldStart(
                    listOf(
                        candidate(1, "rice_porridge", known),
                        candidate(2, "rice_porridge", known),
                        candidate(3, "rice_porridge", known),
                        candidate(4, "soup", known),
                        candidate(5, "noodle", known),
                    ),
                )

            assertThat(result.recommendations.map { it.foodId }).containsExactly(1L, 2L, 4L, 5L)
        }
    }
}
