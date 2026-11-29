package com.gerd.domain.recommendation.engine

import java.time.Duration
import java.time.Instant

internal class WeightedRecord(
    val record: RecordedFood,
    val weight: Double,
    val vector: FeatureVector,
    val attributes: FeatureVector,
)

internal class RecommendationContext private constructor(
    val input: RecommendationInput,
    val weighted: List<WeightedRecord>,
    val profile: FeatureVector,
    val situation: Map<String, Double>,
    val riskProfile: UserRiskProfile,
    val recordedIds: Set<Long>,
    val recordCategories: Set<String>,
) {
    val config: EngineConfig get() = input.config
    val now: Instant get() = input.now
    val status: RecommendationProfileStatus
        get() =
            if (weighted.any { it.record.state != null }) {
                RecommendationProfileStatus.PERSONALIZED
            } else {
                RecommendationProfileStatus.NO_STATE
            }

    companion object {
        fun from(input: RecommendationInput): RecommendationContext? {
            val config = input.config
            val windowStart = input.now.minus(Duration.ofDays(config.lookbackDays))
            val records = input.recentRecords.filter { !it.recordedAt.isBefore(windowStart) }
            if (records.isEmpty()) return null

            val weighted =
                records.map {
                    val vector = recordVector(it.features, config)
                    WeightedRecord(it, recencyWeight(it.recordedAt, input.now, config.halfLifeDays), vector, attributeVector(vector))
                }
            return RecommendationContext(
                input = input,
                weighted = weighted,
                profile = tasteProfile(weighted, config),
                situation = situationMultipliers(input.now, config),
                riskProfile = UserRiskProfile.build(input.user, records, input.recentSymptoms, input.now, config),
                recordedIds = input.recentRecords.map { it.foodId }.toSet(),
                recordCategories = records.mapNotNull { it.features.categoryCode }.toSet(),
            )
        }

        private fun tasteProfile(
            records: List<WeightedRecord>,
            config: EngineConfig,
        ): FeatureVector {
            val sum = mutableMapOf<String, Double>()
            var totalWeight = 0.0
            records.forEach { record ->
                val weight = record.weight * if (record.record.state == MealState.COMFORTABLE) config.comfortWeight else 1.0
                totalWeight += weight
                record.vector.forEach { (dimension, value) -> sum.merge(dimension, value * weight, Double::plus) }
            }
            return sum.mapValues { it.value / totalWeight }
        }

        private fun situationMultipliers(
            now: Instant,
            config: EngineConfig,
        ): Map<String, Double> {
            val hour = now.atZone(config.zone).hour
            val lateNight = hour >= config.lateNightStartHour || hour < config.lateNightEndHour
            return if (lateNight) config.lateNightDimensions.associateWith { config.lateNightRiskMultiplier } else emptyMap()
        }
    }
}
