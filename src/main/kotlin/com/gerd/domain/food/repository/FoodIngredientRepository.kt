package com.gerd.domain.food.repository

import com.gerd.domain.food.entity.FoodIngredient
import com.gerd.domain.food.repository.dto.FoodTagCodeDTO
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface FoodIngredientRepository : JpaRepository<FoodIngredient, Long> {
    @Query(
        "select new com.gerd.domain.food.repository.dto.FoodTagCodeDTO(fi.foodId, fi.ingredientCode) " +
            "from FoodIngredient fi where fi.foodId in :foodIds",
    )
    fun findTagCodesByFoodIdIn(foodIds: Collection<Long>): List<FoodTagCodeDTO>
}
