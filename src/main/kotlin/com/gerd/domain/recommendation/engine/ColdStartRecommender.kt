package com.gerd.domain.recommendation.engine

internal class ColdStartRecommender(
    private val candidateFilter: CandidateFilter,
    private val diversityReranker: DiversityReranker,
) {
    fun recommend(
        input: RecommendationInput,
        profileStatus: RecommendationProfileStatus = RecommendationProfileStatus.NO_RECORD,
    ): RecommendationResult {
        val config = input.config
        val riskProfile = UserRiskProfile.build(input.user, emptyList(), input.recentSymptoms, input.now, config)
        val situation = situationMultipliers(input.now, config)

        val sorted =
            candidateFilter
                .allergenSafe(input.candidates, input.user)
                .filter { it.features.attributes.isNotEmpty() || it.features.triggerTags.isNotEmpty() }
                .mapNotNull { candidate ->
                    val riskVector = candidate.features.riskDimensions(config)
                    val risk = riskProfile.risk(riskVector, situation)
                    if (riskVector.any { it in input.user.triggerTags } || risk >= config.riskExcludeThreshold) {
                        null
                    } else {
                        ScoredCandidate(candidate, suitability(candidate.features, riskVector, risk, config), false, emptyMap(), riskVector)
                    }
                }.sortedWith(compareByDescending<ScoredCandidate> { it.score }.thenBy { it.candidate.foodId })

        val recommendations =
            diversityReranker.rerank(sorted, config).mapIndexed { index, it ->
                RecommendedFood(
                    it.candidate.foodId,
                    index + 1,
                    it.score,
                    listOfNotNull(healthReason(it.candidate.features, it.riskVector, config)),
                )
            }
        return RecommendationResult(recommendations, profileStatus, config.modelVersion)
    }
}
