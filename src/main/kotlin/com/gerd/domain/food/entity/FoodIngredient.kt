package com.gerd.domain.food.entity

import com.gerd.global.common.entity.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint

@Entity
@Table(
    name = "food_ingredients",
    uniqueConstraints = [UniqueConstraint(name = "uq_food_ingredients_food_ingredient", columnNames = ["food_id", "ingredient_code"])],
    indexes = [Index(name = "idx_food_ingredients_food_id", columnList = "food_id")],
)
class FoodIngredient(
    @Column(name = "food_id", nullable = false)
    val foodId: Long,
    @Column(name = "ingredient_code", nullable = false, length = 50)
    val ingredientCode: String,
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "food_ingredient_id")
    val id: Long? = null,
) : BaseEntity()
