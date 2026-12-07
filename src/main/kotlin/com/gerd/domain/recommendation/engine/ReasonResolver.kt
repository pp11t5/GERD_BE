package com.gerd.domain.recommendation.engine

import java.time.Duration

internal fun healthReason(
    features: FoodFeatures,
    riskVector: Set<String>,
    config: EngineConfig,
): ReasonCode? =
    when {
        riskVector.isNotEmpty() -> null
        features.categoryCode in config.gentleCategories -> ReasonCode.GENTLE_COOKING
        features.attributes.isNotEmpty() -> ReasonCode.LOW_RISK
        else -> null
    }

internal class ReasonResolver(
    private val context: RecommendationContext,
) {
    private val config = context.config

    fun resolve(scored: ScoredCandidate): List<ReasonCode> {
        val records = context.weighted
        val category = scored.candidate.features.categoryCode
        val candidateTags = scored.candidate.features.attributes
        val primary =
            when {
                category != null && records.any { it.record.features.categoryCode == category } -> {
                    ReasonCode.SAME_CATEGORY
                }

                category != null && records.any { isSimilarCategory(it.record.features.categoryCode, category) } -> {
                    ReasonCode.SIMILAR_CATEGORY
                }

                records.any {
                    it.record.features.attributes
                        .any { tag -> tag in candidateTags }
                } -> {
                    ReasonCode.SHARED_ATTRIBUTE
                }

                else -> {
                    null
                }
            }

        val nearest = records.maxByOrNull { cosine(it.vector, scored.vector) }
        val recent =
            nearest != null &&
                Duration.between(nearest.record.recordedAt, context.now) <= Duration.ofDays(config.recentPreferenceDays)

        return listOfNotNull(
            healthReason(
                scored.candidate.features,
                scored.riskVector,
                config,
            ),
            primary,
            ReasonCode.RECENT_PREFERENCE.takeIf {
                recent
            },
        )
    }

    private fun isSimilarCategory(
        recordCategory: String?,
        candidateCategory: String,
    ) = recordCategory != null && (config.categorySimilarity[recordCategory]?.get(candidateCategory) ?: 0.0) > 0.0
}
