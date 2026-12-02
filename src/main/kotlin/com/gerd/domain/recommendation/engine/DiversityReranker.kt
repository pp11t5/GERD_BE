package com.gerd.domain.recommendation.engine

internal class DiversityReranker {
    fun rerank(
        sorted: List<ScoredCandidate>,
        config: EngineConfig,
    ): List<ScoredCandidate> {
        val picked = mutableListOf<ScoredCandidate>()
        val skipped = mutableListOf<ScoredCandidate>()
        val perCategory = mutableMapOf<String, Int>()
        for (candidate in sorted) {
            if (picked.size >= config.limit) break
            val category = candidate.candidate.features.categoryCode
            if (category == null || perCategory.getOrDefault(category, 0) < config.maxPerCategory) {
                picked += candidate
                if (category != null) perCategory.merge(category, 1, Int::plus)
            } else {
                skipped += candidate
            }
        }
        val filled = picked + skipped.take(config.limit - picked.size)
        val originalIndices =
            buildMap {
                sorted.forEachIndexed { index, candidate -> putIfAbsent(candidate, index) }
            }
        return filled.sortedBy { originalIndices.getValue(it) }
    }
}
