package com.gerd.domain.recommendation.engine

import org.springframework.stereotype.Component

@Component
class RecommendationEngine {
    private val candidateFilter = CandidateFilter()
    private val diversityReranker = DiversityReranker()

    fun recommend(input: RecommendationInput): RecommendationResult {
        val config = input.config
        val context =
            RecommendationContext.from(input)
                ?: return ColdStartRecommender(candidateFilter, diversityReranker).recommend(input)

        if (context.profile.isEmpty()) {
            return ColdStartRecommender(candidateFilter, diversityReranker)
                .recommend(input, RecommendationProfileStatus.NO_STATE)
        }

        val scorer = CandidateScorer(context)
        val reasons = ReasonResolver(context)

        val sorted =
            candidateFilter
                .filter(input.candidates, context)
                .mapNotNull { scorer.score(it) }
                .sortedWith(
                    compareByDescending<ScoredCandidate> { it.score }
                        .thenByDescending { it.sameCategory }
                        .thenBy { it.candidate.foodId },
                )

        val recommendations =
            diversityReranker
                .rerank(sorted, config)
                .mapIndexed { index, it -> RecommendedFood(it.candidate.foodId, index + 1, it.score, reasons.resolve(it)) }

        return RecommendationResult(recommendations, context.status, config.modelVersion)
    }
}
