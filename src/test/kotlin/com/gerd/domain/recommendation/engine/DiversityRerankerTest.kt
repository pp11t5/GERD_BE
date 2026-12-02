package com.gerd.domain.recommendation.engine

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class DiversityRerankerTest {
    private val reranker = DiversityReranker()
    private val config = EngineConfig(limit = 4, maxPerCategory = 2)

    private fun scored(
        id: Long,
        category: String?,
        score: Double,
    ) = ScoredCandidate(
        candidate = CandidateFood(id, FoodFeatures(categoryCode = category)),
        score = score,
        sameCategory = false,
        vector = emptyMap(),
        riskVector = emptySet(),
    )

    private fun ids(result: List<ScoredCandidate>) = result.map { it.candidate.foodId }

    @Test
    fun `한 카테고리는 상한까지만 고른다`() {
        val sorted =
            listOf(
                scored(1, "a", 0.9),
                scored(2, "a", 0.8),
                scored(3, "a", 0.7),
                scored(4, "b", 0.6),
                scored(5, "c", 0.5),
            )

        assertThat(ids(reranker.rerank(sorted, config))).containsExactly(1, 2, 4, 5)
    }

    @Test
    fun `후보가 부족하면 건너뛴 후보를 점수순으로 채워 limit까지 채운다`() {
        val sorted =
            listOf(
                scored(1, "a", 0.9),
                scored(2, "a", 0.8),
                scored(3, "a", 0.7),
                scored(4, "a", 0.6),
                scored(5, "b", 0.5),
            )

        assertThat(ids(reranker.rerank(sorted, config))).containsExactly(1, 2, 3, 5)
    }

    @Test
    fun `카테고리가 없는 음식은 상한 대상에서 제외한다`() {
        val sorted = (1L..5L).map { scored(it, null, 1.0 - it * 0.1) }

        assertThat(ids(reranker.rerank(sorted, config))).containsExactly(1, 2, 3, 4)
    }

    @Test
    fun `결과는 점수 높은 순서를 유지한다`() {
        val sorted =
            listOf(
                scored(1, "a", 0.9),
                scored(2, "a", 0.8),
                scored(3, "a", 0.7),
                scored(4, "b", 0.6),
                scored(5, "b", 0.5),
                scored(6, "b", 0.4),
            )

        val result = reranker.rerank(sorted, config)

        assertThat(result.map { it.score }).isSortedAccordingTo(Comparator.reverseOrder())
        assertThat(ids(result)).containsExactly(1, 2, 4, 5)
    }

    @Test
    fun `후보 수가 limit 이하이면 그대로 반환한다`() {
        val sorted = listOf(scored(1, "a", 0.9), scored(2, "a", 0.8), scored(3, "a", 0.7))

        assertThat(ids(reranker.rerank(sorted, config))).containsExactly(1, 2, 3)
    }

    @Test
    fun `입력에 없는 후보는 결과에 나타나지 않는다`() {
        val sorted = listOf(scored(1, "a", 0.9), scored(2, "b", 0.8))

        assertThat(ids(reranker.rerank(sorted, config))).containsExactlyInAnyOrder(1, 2)
    }
}
