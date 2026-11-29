package com.gerd.domain.recommendation.service

import com.gerd.domain.food.repository.FoodRepository
import com.gerd.domain.food.service.FoodCategoryReader
import com.gerd.domain.recommendation.engine.CandidateFood
import com.gerd.domain.recommendation.engine.FoodFeatures
import com.gerd.domain.recommendation.engine.RecommendationEngine
import com.gerd.domain.recommendation.engine.RecordedFood
import com.gerd.domain.recommendation.engine.UserSignals
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.temporal.ChronoUnit

class HomeRecommendationServiceTest {
    private val now = Instant.parse("2026-11-29T00:00:00Z")
    private val dataSource = mock<RecommendationDataSource>()

    private fun service() =
        HomeRecommendationService(dataSource, RecommendationEngine(), mock<FoodRepository>(), mock<FoodCategoryReader>())

    @Test
    fun `데이터 소스의 기록과 후보로 엔진 결과를 반환한다`() {
        whenever(dataSource.loadUserSignals(7L)).thenReturn(UserSignals())
        whenever(dataSource.loadRecentRecords(eq(7L), any()))
            .thenReturn(listOf(RecordedFood(1L, FoodFeatures(categoryCode = "noodle"), now.minus(1, ChronoUnit.DAYS))))
        whenever(dataSource.loadCandidates()).thenReturn(listOf(CandidateFood(2L, FoodFeatures(categoryCode = "noodle"))))
        whenever(dataSource.loadRecentSymptoms(eq(7L), any())).thenReturn(emptyList())

        val result = service().recommend(userId = 7L, now = now)

        assertThat(result.recommendations.map { it.foodId }).containsExactly(2L)
    }

    @Test
    fun `기록 조회 시작 시각은 now에서 lookbackDays를 뺀 값이다`() {
        whenever(dataSource.loadUserSignals(7L)).thenReturn(UserSignals())
        whenever(dataSource.loadRecentRecords(eq(7L), any())).thenReturn(emptyList())
        whenever(dataSource.loadCandidates()).thenReturn(emptyList())
        whenever(dataSource.loadRecentSymptoms(eq(7L), any())).thenReturn(emptyList())

        service().recommend(userId = 7L, now = now)

        verify(dataSource).loadRecentRecords(7L, now.minus(60, ChronoUnit.DAYS))
    }
}
