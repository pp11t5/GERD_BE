package com.gerd.domain.recommendation.service

import com.gerd.domain.food.repository.FoodRepository
import com.gerd.domain.food.service.FoodCategoryReader
import com.gerd.domain.recommendation.dto.HomeRecommendationResponseDTO
import com.gerd.domain.recommendation.engine.EngineConfig
import com.gerd.domain.recommendation.engine.RecommendationEngine
import com.gerd.domain.recommendation.engine.RecommendationInput
import com.gerd.domain.recommendation.engine.RecommendationResult
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant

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
        val displayNames = foodCategoryReader.getAll().associate { it.code to it.displayName }
        val categoryNames =
            foodCategoryReader
                .loadPrimaryByFoodIds(foodIds)
                .mapNotNull { (foodId, code) -> displayNames[code]?.let { foodId to it } }
                .toMap()

        return HomeRecommendationAssembler.assemble(result, foods, categoryNames)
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
