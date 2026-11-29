package com.gerd.domain.recommendation.engine

import kotlin.math.min

internal class ScoredCandidate(
    val candidate: CandidateFood,
    val score: Double,
    val sameCategory: Boolean,
    val vector: FeatureVector,
    val riskVector: Set<String>,
)

internal class CandidateScorer(
    private val context: RecommendationContext,
) {
    private val config = context.config

    fun score(candidate: CandidateFood): ScoredCandidate? {
        val vector = featureVector(candidate.features, config)
        val similarity = cosine(context.profile, vector)
        val discomfort = discomfortRisk(vector)
        val riskVector = candidate.features.riskDimensions(config)
        val profileRisk = context.riskProfile.risk(riskVector, context.situation)
        if (similarity <= 0.0 ||
            profileRisk >= config.riskExcludeThreshold ||
            (discomfort.attributeBased && discomfort.value >= config.avoidThreshold)
        ) {
            return null
        }
        return ScoredCandidate(
            candidate = candidate,
            score = tasteScore(similarity, candidate) * suitability(candidate, riskVector, profileRisk + discomfort.value),
            sameCategory = candidate.features.categoryCode in context.recordCategories,
            vector = vector,
            riskVector = riskVector,
        )
    }

    private fun tasteScore(
        similarity: Double,
        candidate: CandidateFood,
    ): Double {
        val categoryBonus = if (candidate.features.categoryCode in context.recordCategories) config.sameCategoryBonus else 0.0
        val missingPenalty = if (candidate.features.attributes.isEmpty()) config.missingAttributePenalty else 0.0
        return (similarity + categoryBonus - missingPenalty).coerceAtLeast(0.0)
    }

    private fun suitability(
        candidate: CandidateFood,
        riskVector: Set<String>,
        risk: Double,
    ): Double {
        val gentle = candidate.features.categoryCode in config.gentleCategories && riskVector.isEmpty()
        val gentleFactor = if (gentle) 1.0 + config.gentleCookingBonus else 1.0
        return (1.0 - min(1.0, risk) * config.riskPenalty) * gentleFactor
    }

    private fun discomfortRisk(vector: FeatureVector): DiscomfortRisk {
        val attributes = attributeVector(vector)
        var attributeBased = false

        fun similarity(record: WeightedRecord): Double =
            if (record.attributes.isNotEmpty() && attributes.isNotEmpty()) {
                attributeBased = true
                cosine(record.attributes, attributes)
            } else {
                cosine(record.vector, vector)
            }

        val discomfort =
            context.weighted
                .filter { it.record.state == MealState.UNCOMFORTABLE }
                .sumOf { it.weight * similarity(it) }
        val relief =
            context.weighted
                .filter { it.record.state == MealState.COMFORTABLE }
                .sumOf { it.weight * similarity(it) } * config.comfortRelief
        return DiscomfortRisk(maxOf(0.0, discomfort - relief), attributeBased)
    }

    private class DiscomfortRisk(
        val value: Double,
        val attributeBased: Boolean,
    )
}
