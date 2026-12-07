package com.gerd.domain.food.repository

import com.gerd.domain.food.entity.Food
import com.gerd.domain.food.entity.FoodTrigger
import com.gerd.domain.food.entity.TriggerLabel
import com.gerd.domain.food.entity.enums.FoodSource
import com.gerd.domain.food.entity.enums.FoodVisibility
import com.gerd.domain.food.entity.enums.TriggerReviewStatus
import com.gerd.global.config.QuerydslTestConfig
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles

@ActiveProfiles("test")
@DataJpaTest
@Import(QuerydslTestConfig::class)
class FoodTriggerRepositoryTest
    @Autowired
    constructor(
        private val foodTriggerRepository: FoodTriggerRepository,
        private val em: EntityManager,
    ) {
        @Test
        fun `검수 상태를 지정하지 않으면 검수 완료로 저장된다`() {
            val trigger = saveTrigger(saveFood("커피"), saveLabel("caffeine"))
            em.flush()
            em.clear()

            val saved = foodTriggerRepository.findAll().single { it.id == trigger.id }

            assertThat(saved.reviewStatus).isEqualTo(TriggerReviewStatus.REVIEWED)
        }

        @Test
        fun `자동 생성된 트리거가 붙은 음식만 검수 대기로 조회한다`() {
            val label = saveLabel("spicy")
            val auto = saveFood("고추장찌개")
            val reviewed = saveFood("불닭")
            saveTrigger(auto, label, TriggerReviewStatus.AUTO)
            saveTrigger(reviewed, label, TriggerReviewStatus.REVIEWED)
            em.flush()
            em.clear()

            val result = foodTriggerRepository.findFoodIdsByReviewStatus(TriggerReviewStatus.AUTO)

            assertThat(result).containsExactly(auto.id)
        }

        private fun saveFood(name: String): Food =
            Food(name = name, source = FoodSource.SEED, visibility = FoodVisibility.PUBLIC).also {
                em.persist(it)
            }

        private fun saveLabel(code: String): TriggerLabel = TriggerLabel(code = code, displayName = code).also { em.persist(it) }

        private fun saveTrigger(
            food: Food,
            label: TriggerLabel,
            status: TriggerReviewStatus = TriggerReviewStatus.REVIEWED,
        ): FoodTrigger = FoodTrigger(food = food, triggerLabel = label, reviewStatus = status).also { em.persist(it) }
    }
