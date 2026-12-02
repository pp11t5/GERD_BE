package com.gerd.domain.recommendation.service

import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO.ProfileStatus
import com.gerd.domain.recommendation.engine.ReasonCode
import com.gerd.domain.recommendation.engine.RecommendationProfileStatus
import com.gerd.domain.recommendation.engine.RecommendationResult
import com.gerd.domain.recommendation.engine.RecommendedFood
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO.ReasonCode as ResponseReasonCode

class HomeRecommendationAssemblerTest {
    private fun result(
        status: RecommendationProfileStatus = RecommendationProfileStatus.PERSONALIZED,
        vararg foods: RecommendedFood,
    ) = RecommendationResult(foods.toList(), status, "content-v1")

    private fun food(
        id: Long,
        vararg reasons: ReasonCode,
    ) = RecommendedFood(id, rank = 1, score = 1.0, reasonCodes = reasons.toList())

    private val udonId = UUID.fromString("9b1c0e6a-2b3c-4d5e-8f90-1a2b3c4d5e6f")

    private fun assemble(
        result: RecommendationResult,
        foods: Map<Long, FoodRef> = mapOf(1L to FoodRef(udonId, "우동")),
        categories: Map<Long, String> = mapOf(1L to "면류"),
    ) = HomeRecommendationAssembler.assemble(result, foods, categories)

    @Test
    fun `프로필 상태를 응답 상태로 옮긴다`() {
        val response = assemble(result(RecommendationProfileStatus.NO_RECORD))

        assertThat(response.profileStatus).isEqualTo(ProfileStatus.NO_RECORD)
        assertThat(response.foods).isEmpty()
    }

    @Test
    fun `음식명과 카테고리명을 채운다`() {
        val response = assemble(result(foods = arrayOf(food(1, ReasonCode.SAME_CATEGORY))))

        assertThat(response.foods.single().externalId).isEqualTo(udonId.toString())
        assertThat(response.foods.single().foodName).isEqualTo("우동")
        assertThat(response.foods.single().categoryName).isEqualTo("면류")
    }

    @Test
    fun `같은 카테고리와 유사 카테고리는 카테고리명 문구를 쓴다`() {
        val same = assemble(result(foods = arrayOf(food(1, ReasonCode.SAME_CATEGORY))))
        val similar = assemble(result(foods = arrayOf(food(1, ReasonCode.SIMILAR_CATEGORY))))

        assertThat(same.foods.single().reasonLabel).isEqualTo("비슷한 면류 메뉴")
        assertThat(similar.foods.single().reasonLabel).isEqualTo("비슷한 면류 메뉴")
    }

    @Test
    fun `공통 속성 이유는 특징 문구를 쓴다`() {
        val response = assemble(result(foods = arrayOf(food(1, ReasonCode.SHARED_ATTRIBUTE))))

        assertThat(response.foods.single().reasonLabel).isEqualTo("비슷한 특징의 메뉴")
    }

    @Test
    fun `건강 기준 이유는 취향 이유보다 먼저 문구가 된다`() {
        val gentle = assemble(result(foods = arrayOf(food(1, ReasonCode.GENTLE_COOKING, ReasonCode.SAME_CATEGORY))))
        val lowRisk = assemble(result(foods = arrayOf(food(1, ReasonCode.LOW_RISK, ReasonCode.SAME_CATEGORY))))

        assertThat(gentle.foods.single().reasonLabel).isEqualTo("부드러운 조리법")
        assertThat(lowRisk.foods.single().reasonLabel).isEqualTo("기록된 자극 요소가 없는 메뉴")
    }

    @Test
    fun `근거가 없거나 최근 선호만 있으면 reasonLabel은 null`() {
        val none = assemble(result(foods = arrayOf(food(1))))
        val recentOnly = assemble(result(foods = arrayOf(food(1, ReasonCode.RECENT_PREFERENCE))))

        assertThat(none.foods.single().reasonLabel).isNull()
        assertThat(recentOnly.foods.single().reasonLabel).isNull()
    }

    @Test
    fun `카테고리가 없는 음식은 기타로 표시한다`() {
        val response = assemble(result(foods = arrayOf(food(1))), categories = emptyMap())

        assertThat(response.foods.single().categoryName).isEqualTo("기타")
    }

    @Test
    fun `음식 정보를 찾을 수 없는 추천은 건너뛴다`() {
        val response = assemble(result(foods = arrayOf(food(1), food(99))))

        assertThat(response.foods.map { it.externalId }).containsExactly(udonId.toString())
    }

    @Test
    fun `reasonCode는 reasonLabel과 같은 근거를 가리킨다`() {
        fun code(vararg reasons: ReasonCode) = assemble(result(foods = arrayOf(food(1, *reasons)))).foods.single().reasonCode

        assertThat(code(ReasonCode.GENTLE_COOKING, ReasonCode.SAME_CATEGORY)).isEqualTo(ResponseReasonCode.GENTLE_COOKING)
        assertThat(code(ReasonCode.LOW_RISK, ReasonCode.SAME_CATEGORY)).isEqualTo(ResponseReasonCode.LOW_RISK)
        assertThat(code(ReasonCode.SAME_CATEGORY)).isEqualTo(ResponseReasonCode.SAME_CATEGORY)
        assertThat(code(ReasonCode.SIMILAR_CATEGORY)).isEqualTo(ResponseReasonCode.SIMILAR_CATEGORY)
        assertThat(code(ReasonCode.SHARED_ATTRIBUTE)).isEqualTo(ResponseReasonCode.SHARED_ATTRIBUTE)
    }

    @Test
    fun `근거가 없으면 reasonCode도 null`() {
        val none = assemble(result(foods = arrayOf(food(1))))
        val recentOnly = assemble(result(foods = arrayOf(food(1, ReasonCode.RECENT_PREFERENCE))))
        val noCategory = assemble(result(foods = arrayOf(food(1, ReasonCode.SAME_CATEGORY))), categories = emptyMap())

        assertThat(none.foods.single().reasonCode).isNull()
        assertThat(recentOnly.foods.single().reasonCode).isNull()
        assertThat(noCategory.foods.single().reasonCode).isNull()
        assertThat(noCategory.foods.single().reasonLabel).isNull()
    }
}
