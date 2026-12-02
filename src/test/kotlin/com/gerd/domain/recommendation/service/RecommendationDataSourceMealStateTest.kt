package com.gerd.domain.recommendation.service

import com.gerd.domain.recommendation.engine.MealState
import com.gerd.domain.symptom.entity.enums.SymptomState
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RecommendationDataSourceMealStateTest {
    @Test
    fun `불편 증상이 하나라도 있으면 UNCOMFORTABLE`() {
        val state = RecommendationDataSource.resolveMealState(listOf(SymptomState.COMFORTABLE, SymptomState.UNCOMFORTABLE))

        assertThat(state).isEqualTo(MealState.UNCOMFORTABLE)
    }

    @Test
    fun `심각 증상도 UNCOMFORTABLE`() {
        assertThat(RecommendationDataSource.resolveMealState(listOf(SymptomState.SEVERE))).isEqualTo(MealState.UNCOMFORTABLE)
    }

    @Test
    fun `불편 없이 편안 또는 양호가 있으면 COMFORTABLE`() {
        assertThat(RecommendationDataSource.resolveMealState(listOf(SymptomState.GOOD, SymptomState.NORMAL)))
            .isEqualTo(MealState.COMFORTABLE)
    }

    @Test
    fun `보통만 있으면 null`() {
        assertThat(RecommendationDataSource.resolveMealState(listOf(SymptomState.NORMAL))).isNull()
    }

    @Test
    fun `증상이 없으면 null`() {
        assertThat(RecommendationDataSource.resolveMealState(emptyList())).isNull()
    }
}
