package com.gerd.domain.judgment.service

import com.gerd.domain.judgment.dto.LlmInputSnapshotDTO.TagDTO
import com.gerd.domain.judgment.dto.enums.JudgmentGrade
import com.gerd.domain.judgment.dto.enums.SymptomSensitivity
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class SafetyOverrideRuleTest {

    private val rule = SafetyOverrideRule()

    private val caffeine = TagDTO("caffeine", "카페인")
    private val spicy = TagDTO("spicy", "매운 음식")
    private val milk = TagDTO("milk", "우유")
    private val peanut = TagDTO("peanut", "땅콩")

    @Nested
    inner class `알레르겐 교집합` {

        @Test
        fun `치명 위험군 알레르겐이 매치되면 등급 불문 RISK로 강등한다`() {
            JudgmentGrade.entries.forEach { llmGrade ->
                val result = rule.apply(
                    llmGrade = llmGrade,
                    foodTriggers = emptyList(),
                    foodAllergens = listOf(peanut),
                    userTriggers = emptyList(),
                    userAllergens = listOf(peanut),
                )

                assertThat(result.grade).isEqualTo(JudgmentGrade.RISK)
                assertThat(result.allergenMatches).containsExactly(peanut)
            }
        }

        @Test
        fun `일반 알레르겐 매치는 RECOMMEND만 CAUTION으로 강등한다`() {
            JudgmentGrade.entries.forEach { llmGrade ->
                val result = rule.apply(
                    llmGrade = llmGrade,
                    foodTriggers = emptyList(),
                    foodAllergens = listOf(milk),
                    userTriggers = emptyList(),
                    userAllergens = listOf(milk),
                )

                assertThat(result.grade).isEqualTo(
                    if (llmGrade == JudgmentGrade.RECOMMEND) JudgmentGrade.CAUTION else llmGrade,
                )
                assertThat(result.criticalAllergenMatches).isEmpty()
            }
        }
    }

    @Nested
    inner class `트리거 교집합` {

        @Test
        fun `트리거가 매치되면 RECOMMEND는 CAUTION으로 강등한다`() {
            val result = rule.apply(
                llmGrade = JudgmentGrade.RECOMMEND,
                foodTriggers = listOf(caffeine),
                foodAllergens = emptyList(),
                userTriggers = listOf(caffeine, spicy),
                userAllergens = emptyList(),
            )

            assertThat(result.grade).isEqualTo(JudgmentGrade.CAUTION)
            assertThat(result.triggerMatches).containsExactly(caffeine)
        }

        @Test
        fun `트리거가 매치돼도 CAUTION과 RISK는 LLM 등급을 유지한다(승급 없음)`() {
            listOf(JudgmentGrade.CAUTION, JudgmentGrade.RISK).forEach { llmGrade ->
                val result = rule.apply(
                    llmGrade = llmGrade,
                    foodTriggers = listOf(caffeine),
                    foodAllergens = emptyList(),
                    userTriggers = listOf(caffeine),
                    userAllergens = emptyList(),
                )

                assertThat(result.grade).isEqualTo(llmGrade)
            }
        }
    }

    @Nested
    inner class `교집합 없음` {

        @Test
        fun `매치가 없으면 LLM 등급을 그대로 반환한다`() {
            val result = rule.apply(
                llmGrade = JudgmentGrade.RECOMMEND,
                foodTriggers = listOf(caffeine),
                foodAllergens = listOf(milk),
                userTriggers = listOf(spicy),
                userAllergens = listOf(peanut),
            )

            assertThat(result.grade).isEqualTo(JudgmentGrade.RECOMMEND)
            assertThat(result.allergenMatches).isEmpty()
            assertThat(result.triggerMatches).isEmpty()
        }
    }

    @Nested
    inner class `증상 민감도` {

        private fun apply(
            grade: JudgmentGrade,
            sensitivity: SymptomSensitivity,
            foodTriggers: List<TagDTO> = listOf(spicy),
        ) = rule.apply(
            llmGrade = grade,
            foodTriggers = foodTriggers,
            foodAllergens = emptyList(),
            userTriggers = emptyList(),
            userAllergens = emptyList(),
            symptomSensitivity = sensitivity,
        )

        @Test
        fun `민감도가 높으면 사용자 트리거가 아니어도 트리거 태그가 있는 RECOMMEND를 CAUTION으로 강등한다`() {
            assertThat(apply(JudgmentGrade.RECOMMEND, SymptomSensitivity.HIGH).grade).isEqualTo(JudgmentGrade.CAUTION)
        }

        @Test
        fun `민감도가 높아도 트리거 태그가 없으면 등급을 유지한다`() {
            assertThat(apply(JudgmentGrade.RECOMMEND, SymptomSensitivity.HIGH, foodTriggers = emptyList()).grade)
                .isEqualTo(JudgmentGrade.RECOMMEND)
        }

        @Test
        fun `민감도가 낮거나 보통이면 등급을 유지한다`() {
            listOf(SymptomSensitivity.LOW, SymptomSensitivity.MEDIUM).forEach {
                assertThat(apply(JudgmentGrade.RECOMMEND, it).grade).isEqualTo(JudgmentGrade.RECOMMEND)
            }
        }

        @Test
        fun `민감도가 높아도 CAUTION과 RISK는 올리거나 내리지 않는다`() {
            assertThat(apply(JudgmentGrade.CAUTION, SymptomSensitivity.HIGH).grade).isEqualTo(JudgmentGrade.CAUTION)
            assertThat(apply(JudgmentGrade.RISK, SymptomSensitivity.HIGH).grade).isEqualTo(JudgmentGrade.RISK)
        }
    }
}
