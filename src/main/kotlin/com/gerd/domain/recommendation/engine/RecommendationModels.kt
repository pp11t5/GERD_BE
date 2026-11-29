package com.gerd.domain.recommendation.engine

import java.time.Instant
import java.time.ZoneId

enum class MealState { COMFORTABLE, UNCOMFORTABLE }

enum class RecommendationProfileStatus { PERSONALIZED, NO_STATE, NO_RECORD }

enum class ReasonCode { GENTLE_COOKING, LOW_RISK, SAME_CATEGORY, SIMILAR_CATEGORY, SHARED_ATTRIBUTE, RECENT_PREFERENCE }

enum class SymptomLevel { UNCOMFORTABLE, SEVERE }

data class SymptomSignal(
    val level: SymptomLevel,
    val occurredAt: Instant,
)

data class FoodFeatures(
    val categoryCode: String? = null,
    val attributes: Set<String> = emptySet(),
    val triggerTags: Set<String> = emptySet(),
    val allergenTags: Set<String> = emptySet(),
)

data class UserSignals(
    val triggerTags: Set<String> = emptySet(),
    val allergyTags: Set<String> = emptySet(),
)

data class RecordedFood(
    val foodId: Long,
    val features: FoodFeatures,
    val recordedAt: Instant,
    val state: MealState? = null,
)

data class CandidateFood(
    val foodId: Long,
    val features: FoodFeatures,
)

data class EngineConfig(
    val lookbackDays: Long = 60,
    val halfLifeDays: Double = 14.0,
    val riskPenalty: Double = 0.8,
    val limit: Int = 4,
    val maxPerCategory: Int = 2,
    val sameCategoryBonus: Double = 0.1,
    val comfortWeight: Double = 1.3,
    val recentPreferenceDays: Long = 7,
    val missingAttributePenalty: Double = 0.1,
    val comfortRelief: Double = 0.5,
    val avoidThreshold: Double = 0.8,
    val gentleCookingBonus: Double = 0.6,
    val gentleCategories: Set<String> = setOf("rice_porridge", "steam_boil"),
    val generalRiskWeight: Double = 0.3,
    val registeredTriggerWeight: Double = 0.5,
    val profileConfidenceK: Double = 10.0,
    val profileLearnRate: Double = 0.5,
    val riskExcludeThreshold: Double = 0.6,
    val nutrientDimensions: Map<String, String> =
        mapOf(
            "nutrient:high_satfat" to "saturated_fat",
            "nutrient:high_sodium" to "sodium",
            "nutrient:high_sugar" to "sugar",
        ),
    val zone: ZoneId = ZoneId.of("Asia/Seoul"),
    val lateNightStartHour: Int = 21,
    val lateNightEndHour: Int = 5,
    val lateNightDimensions: Set<String> = setOf("saturated_fat", "fried_fatty"),
    val lateNightRiskMultiplier: Double = 1.5,
    val lateNightEvidenceDiscount: Double = 0.5,
    val sensitivityWindowDays: Long = 14,
    val sensitivityHalfLifeDays: Double = 3.0,
    val uncomfortableSymptomScore: Double = 0.5,
    val severeSymptomScore: Double = 1.0,
    val sensitivitySaturation: Double = 3.0,
    val sensitivityBoost: Double = 1.0,
    val suggestMinCount: Int = 3,
    val suggestMinShare: Double = 0.6,
    val categorySimilarity: Map<String, Map<String, Double>> = emptyMap(),
    val tagWeights: Map<String, Double> = emptyMap(),
    val modelVersion: String = "content-v10",
) {
    fun isLateNight(at: Instant): Boolean {
        val hour = at.atZone(zone).hour
        return hour >= lateNightStartHour || hour < lateNightEndHour
    }
}

data class RecommendationInput(
    val user: UserSignals,
    val recentRecords: List<RecordedFood>,
    val candidates: List<CandidateFood>,
    val now: Instant,
    val config: EngineConfig = EngineConfig(),
    val recentSymptoms: List<SymptomSignal> = emptyList(),
)

data class RecommendedFood(
    val foodId: Long,
    val rank: Int,
    val score: Double,
    val reasonCodes: List<ReasonCode>,
)

data class RecommendationResult(
    val recommendations: List<RecommendedFood>,
    val profileStatus: RecommendationProfileStatus,
    val modelVersion: String,
)
