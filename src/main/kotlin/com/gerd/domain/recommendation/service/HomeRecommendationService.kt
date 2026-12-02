package com.gerd.domain.recommendation.service

import com.gerd.domain.food.repository.FoodRepository
import com.gerd.domain.food.service.FoodCategoryReader
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO.ProfileStatus
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO.RecommendedFoodDTO
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO.ReasonCode as ResponseReasonCode
import com.gerd.domain.recommendation.engine.EngineConfig
import com.gerd.domain.recommendation.engine.ReasonCode
import com.gerd.domain.recommendation.engine.RecommendationEngine
import com.gerd.domain.recommendation.engine.RecommendationInput
import com.gerd.domain.recommendation.engine.RecommendationProfileStatus
import com.gerd.domain.recommendation.engine.RecommendationResult
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

internal data class FoodRef(
    val externalId: UUID,
    val name: String,
)

@Service
@Transactional(readOnly = true)
class HomeRecommendationService(
    private val dataSource: RecommendationDataSource,
    private val engine: RecommendationEngine,
    private val foodRepository: FoodRepository,
    private val foodCategoryReader: FoodCategoryReader,
) {
    private val config = EngineConfig()

    fun getHomeRecommendations(userId: Long): HomeRecommendationResponseDTO {
        val result = recommend(userId)
        val foodIds = result.recommendations.map { it.foodId }

        val foods =
            foodRepository
                .findAllById(foodIds)
                .associate { requireNotNull(it.id) to FoodRef(requireNotNull(it.externalId), it.name) }
        val categoryCodes = foodCategoryReader.loadPrimaryByFoodIds(foodIds)

        return result.toHomeRecommendationResponse(foods, categoryCodes)
    }

    internal fun recommend(
        userId: Long,
        now: Instant = Instant.now(),
    ): RecommendationResult {
        val since = now.minus(Duration.ofDays(config.lookbackDays))
        return engine.recommend(
            RecommendationInput(
                user = dataSource.loadUserSignals(userId),
                recentRecords = dataSource.loadRecentRecords(userId, since),
                candidates = dataSource.loadCandidates(),
                now = now,
                config = config,
                recentSymptoms = dataSource.loadRecentSymptoms(userId, now.minus(Duration.ofDays(config.sensitivityWindowDays))),
            ),
        )
    }
}

internal fun RecommendationResult.toHomeRecommendationResponse(
    foods: Map<Long, FoodRef>,
    categoryCodes: Map<Long, String>,
): HomeRecommendationResponseDTO =
    HomeRecommendationResponseDTO(
        profileStatus =
            when (profileStatus) {
                RecommendationProfileStatus.PERSONALIZED -> ProfileStatus.PERSONALIZED
                RecommendationProfileStatus.NO_STATE -> ProfileStatus.NO_STATE
                RecommendationProfileStatus.NO_RECORD -> ProfileStatus.NO_RECORD
            },
        foods =
            recommendations.mapNotNull { food ->
                val ref = foods[food.foodId] ?: return@mapNotNull null
                val categoryCode = categoryCodes[food.foodId]
                RecommendedFoodDTO(
                    externalId = ref.externalId.toString(),
                    foodName = ref.name,
                    categoryCode = categoryCode,
                    reason =
                        when {
                            ReasonCode.GENTLE_COOKING in food.reasonCodes -> ResponseReasonCode.GENTLE_COOKING
                            ReasonCode.LOW_RISK in food.reasonCodes -> ResponseReasonCode.LOW_RISK
                            categoryCode != null && ReasonCode.SAME_CATEGORY in food.reasonCodes -> ResponseReasonCode.SAME_CATEGORY
                            categoryCode != null && ReasonCode.SIMILAR_CATEGORY in food.reasonCodes -> ResponseReasonCode.SIMILAR_CATEGORY
                            ReasonCode.SHARED_ATTRIBUTE in food.reasonCodes -> ResponseReasonCode.SHARED_ATTRIBUTE
                            else -> null
                        },
                )
            },
    )
