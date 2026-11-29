package com.gerd.domain.recommendation.engine

internal class CandidateFilter {
    fun filter(
        candidates: List<CandidateFood>,
        context: RecommendationContext,
    ): List<CandidateFood> =
        candidates
            .filter { it.foodId !in context.recordedIds }
            .filter { isAllergenSafe(it, context.input.user) }

    private fun isAllergenSafe(
        candidate: CandidateFood,
        user: UserSignals,
    ): Boolean {
        if (user.allergyTags.isEmpty()) return true
        val allergens = candidate.features.allergenTags
        return allergens.isNotEmpty() && allergens.none { it in user.allergyTags }
    }
}
