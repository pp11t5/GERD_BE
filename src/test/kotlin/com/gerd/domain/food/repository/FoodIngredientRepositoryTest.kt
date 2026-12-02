package com.gerd.domain.food.repository

import com.gerd.domain.food.entity.FoodIngredient
import com.gerd.global.config.QuerydslTestConfig
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.test.context.ActiveProfiles

@ActiveProfiles("test")
@DataJpaTest
@Import(QuerydslTestConfig::class)
class FoodIngredientRepositoryTest
    @Autowired
    constructor(
        private val foodIngredientRepository: FoodIngredientRepository,
    ) {
        @Test
        fun `요청한 음식들의 재료 코드를 한 번에 조회한다`() {
            foodIngredientRepository.save(FoodIngredient(foodId = 1L, ingredientCode = "닭고기"))
            foodIngredientRepository.save(FoodIngredient(foodId = 1L, ingredientCode = "쌀"))
            foodIngredientRepository.save(FoodIngredient(foodId = 2L, ingredientCode = "돼지고기"))
            foodIngredientRepository.save(FoodIngredient(foodId = 3L, ingredientCode = "두부"))

            val result = foodIngredientRepository.findTagCodesByFoodIdIn(listOf(1L, 2L))

            assertThat(result.map { it.foodId to it.code })
                .containsExactlyInAnyOrder(1L to "닭고기", 1L to "쌀", 2L to "돼지고기")
        }

        @Test
        fun `같은 음식에 같은 재료는 중복 저장할 수 없다`() {
            foodIngredientRepository.saveAndFlush(FoodIngredient(foodId = 1L, ingredientCode = "닭고기"))

            assertThatThrownBy {
                foodIngredientRepository.saveAndFlush(FoodIngredient(foodId = 1L, ingredientCode = "닭고기"))
            }.isInstanceOf(DataIntegrityViolationException::class.java)
        }
    }
