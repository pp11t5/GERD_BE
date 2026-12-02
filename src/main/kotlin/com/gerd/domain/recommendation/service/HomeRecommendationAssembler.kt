package com.gerd.domain.recommendation.service

import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO.ProfileStatus
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO.RecommendedFoodDTO
import com.gerd.domain.recommendation.engine.ReasonCode
import com.gerd.domain.recommendation.engine.RecommendationProfileStatus
import com.gerd.domain.recommendation.engine.RecommendationResult
import java.util.UUID
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO.ReasonCode as ResponseReasonCode

data class FoodRef(
    val externalId: UUID,
    val name: String,
)

object HomeRecommendationAssembler {
    private const val DEFAULT_CATEGORY_NAME = "기타"

    fun assemble(
        result: RecommendationResult,
        foods: Map<Long, FoodRef>,
        categoryNames: Map<Long, String>,
    ): HomeRecommendationResponseDTO =
        HomeRecommendationResponseDTO(
            profileStatus = profileStatus(result.profileStatus),
            foods =
                result.recommendations.mapNotNull { food ->
                    val ref = foods[food.foodId] ?: return@mapNotNull null
                    val categoryName = categoryNames[food.foodId]
                    val reason = reason(food.reasonCodes, categoryName)
                    RecommendedFoodDTO(
                        externalId = ref.externalId.toString(),
                        foodName = ref.name,
                        categoryName = categoryName ?: DEFAULT_CATEGORY_NAME,
                        reasonCode = reason?.first,
                        reasonLabel = reason?.second,
                    )
                },
        )

    private fun profileStatus(status: RecommendationProfileStatus) =
        when (status) {
            RecommendationProfileStatus.PERSONALIZED -> ProfileStatus.PERSONALIZED
            RecommendationProfileStatus.NO_STATE -> ProfileStatus.NO_STATE
            RecommendationProfileStatus.NO_RECORD -> ProfileStatus.NO_RECORD
        }

    private fun reason(
        codes: List<ReasonCode>,
        categoryName: String?,
    ): Pair<ResponseReasonCode, String>? =
        when {
            ReasonCode.GENTLE_COOKING in codes -> {
                ResponseReasonCode.GENTLE_COOKING to "부드러운 조리법"
            }

            ReasonCode.LOW_RISK in codes -> {
                ResponseReasonCode.LOW_RISK to "기록된 자극 요소가 없는 메뉴"
            }

            categoryName != null && ReasonCode.SAME_CATEGORY in codes -> {
                ResponseReasonCode.SAME_CATEGORY to "비슷한 $categoryName 메뉴"
            }

            categoryName != null && ReasonCode.SIMILAR_CATEGORY in codes -> {
                ResponseReasonCode.SIMILAR_CATEGORY to "비슷한 $categoryName 메뉴"
            }

            ReasonCode.SHARED_ATTRIBUTE in codes -> {
                ResponseReasonCode.SHARED_ATTRIBUTE to "비슷한 특징의 메뉴"
            }

            else -> {
                null
            }
        }
}
