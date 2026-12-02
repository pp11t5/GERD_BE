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
    fun assemble(
        result: RecommendationResult,
        foods: Map<Long, FoodRef>,
        categoryCodes: Map<Long, String>,
    ): HomeRecommendationResponseDTO =
        HomeRecommendationResponseDTO(
            profileStatus = profileStatus(result.profileStatus),
            foods =
                result.recommendations.mapNotNull { food ->
                    val ref = foods[food.foodId] ?: return@mapNotNull null
                    val categoryCode = categoryCodes[food.foodId]
                    RecommendedFoodDTO(
                        externalId = ref.externalId.toString(),
                        foodName = ref.name,
                        categoryCode = categoryCode,
                        reason = reason(food.reasonCodes, categoryCode != null),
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
        hasCategory: Boolean,
    ): ResponseReasonCode? =
        when {
            ReasonCode.GENTLE_COOKING in codes -> ResponseReasonCode.GENTLE_COOKING
            ReasonCode.LOW_RISK in codes -> ResponseReasonCode.LOW_RISK
            hasCategory && ReasonCode.SAME_CATEGORY in codes -> ResponseReasonCode.SAME_CATEGORY
            hasCategory && ReasonCode.SIMILAR_CATEGORY in codes -> ResponseReasonCode.SIMILAR_CATEGORY
            ReasonCode.SHARED_ATTRIBUTE in codes -> ResponseReasonCode.SHARED_ATTRIBUTE
            else -> null
        }
}
