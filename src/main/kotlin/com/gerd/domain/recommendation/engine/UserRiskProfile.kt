package com.gerd.domain.recommendation.engine

import java.time.Duration
import java.time.Instant
import kotlin.math.min
import kotlin.math.pow

private const val SECONDS_PER_DAY = 86_400.0

fun FoodFeatures.riskDimensions(config: EngineConfig): Set<String> = triggerTags + attributes.mapNotNull { config.nutrientDimensions[it] }

internal fun recencyWeight(
    at: Instant,
    now: Instant,
    halfLifeDays: Double,
): Double {
    val ageDays = (Duration.between(at, now).seconds / SECONDS_PER_DAY).coerceAtLeast(0.0)
    return 0.5.pow(ageDays / halfLifeDays)
}

class UserRiskProfile private constructor(
    private val registered: Set<String>,
    private val generalWeight: Double,
    private val registeredWeight: Double,
    private val evidence: Map<String, Double>,
    val sensitivity: Double,
) {
    fun risk(
        dimensions: Set<String>,
        multipliers: Map<String, Double> = emptyMap(),
    ): Double = min(1.0, dimensions.sumOf { weight(it) * (multipliers[it] ?: 1.0) })

    fun weight(dimension: String): Double {
        val base = if (dimension in registered) registeredWeight else generalWeight
        return (base + (evidence[dimension] ?: 0.0)).coerceIn(0.0, 1.0)
    }

    companion object {
        fun build(
            user: UserSignals,
            records: List<RecordedFood>,
            symptoms: List<SymptomSignal>,
            now: Instant,
            config: EngineConfig,
        ): UserRiskProfile {
            val windowStart = now.minus(Duration.ofDays(config.lookbackDays))
            val recent = records.filter { !it.recordedAt.isBefore(windowStart) }
            val sensitivity = symptomSensitivity(symptoms, now, config)
            val boost = 1.0 + sensitivity * config.sensitivityBoost
            val withState = recent.count { it.state != null }
            val confidence = withState / (withState + config.profileConfidenceK)
            return UserRiskProfile(
                registered = user.triggerTags,
                generalWeight = config.generalRiskWeight * (1 - confidence) * boost,
                registeredWeight = config.registeredTriggerWeight * boost,
                evidence =
                    evidenceOf(recent, now, config).mapValues { (_, value) ->
                        if (value <
                            0
                        ) {
                            value * (1.0 - sensitivity)
                        } else {
                            value
                        }
                    },
                sensitivity = sensitivity,
            )
        }

        private fun evidenceOf(
            records: List<RecordedFood>,
            now: Instant,
            config: EngineConfig,
        ): Map<String, Double> {
            val evidence = mutableMapOf<String, Double>()
            records.forEach { record ->
                val state = record.state ?: return@forEach
                val dimensions = record.features.riskDimensions(config)
                if (dimensions.isEmpty()) return@forEach
                val sign = if (state == MealState.UNCOMFORTABLE) 1.0 else -config.comfortRelief
                val lateNightMeal = state == MealState.UNCOMFORTABLE && config.isLateNight(record.recordedAt)
                val discount = if (lateNightMeal) config.lateNightEvidenceDiscount else 1.0
                val delta =
                    recencyWeight(record.recordedAt, now, config.halfLifeDays) * sign * config.profileLearnRate / dimensions.size * discount
                dimensions.forEach { evidence.merge(it, delta, Double::plus) }
            }
            return evidence
        }

        private fun symptomSensitivity(
            symptoms: List<SymptomSignal>,
            now: Instant,
            config: EngineConfig,
        ): Double {
            val windowStart = now.minus(Duration.ofDays(config.sensitivityWindowDays))
            val total =
                symptoms
                    .filter { !it.occurredAt.isBefore(windowStart) }
                    .sumOf {
                        val score = if (it.level == SymptomLevel.SEVERE) config.severeSymptomScore else config.uncomfortableSymptomScore
                        score * recencyWeight(it.occurredAt, now, config.sensitivityHalfLifeDays)
                    }
            return min(1.0, total / config.sensitivitySaturation)
        }
    }
}
