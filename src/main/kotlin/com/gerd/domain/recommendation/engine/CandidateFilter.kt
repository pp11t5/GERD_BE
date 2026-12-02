package com.gerd.domain.recommendation.engine

internal class CandidateFilter {
    fun filter(
        candidates: List<CandidateFood>,
        context: RecommendationContext,
    ): List<CandidateFood> = allergenSafe(candidates.filter { it.foodId !in context.recordedIds }, context.input.user)

    fun allergenSafe(
        candidates: List<CandidateFood>,
        user: UserSignals,
    ): List<CandidateFood> = candidates.filter { isAllergenSafe(it, user) }

    private fun isAllergenSafe(
        candidate: CandidateFood,
        user: UserSignals,
    ): Boolean {
        if (user.allergyTags.isEmpty()) return true
        val allergens = candidate.features.allergenTags
        return allergens.isNotEmpty() && allergens.none { it in user.allergyTags }
    }
}
