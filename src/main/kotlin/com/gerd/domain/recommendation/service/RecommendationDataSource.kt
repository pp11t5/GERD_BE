package com.gerd.domain.recommendation.service

import com.gerd.domain.food.entity.enums.FoodSource
import com.gerd.domain.food.entity.enums.FoodVisibility
import com.gerd.domain.food.repository.FoodAllergenRepository
import com.gerd.domain.food.repository.FoodCategoryMapRepository
import com.gerd.domain.food.repository.FoodIngredientRepository
import com.gerd.domain.food.repository.FoodRepository
import com.gerd.domain.food.repository.FoodTriggerRepository
import com.gerd.domain.meal.repository.MealFoodRepository
import com.gerd.domain.onboarding.repository.UserAllergenRepository
import com.gerd.domain.onboarding.repository.UserTriggerRepository
import com.gerd.domain.recommendation.engine.CandidateFood
import com.gerd.domain.recommendation.engine.FoodFeatures
import com.gerd.domain.recommendation.engine.MealState
import com.gerd.domain.recommendation.engine.RecordedFood
import com.gerd.domain.recommendation.engine.SymptomLevel
import com.gerd.domain.recommendation.engine.SymptomSignal
import com.gerd.domain.recommendation.engine.UserSignals
import com.gerd.domain.symptom.entity.enums.SymptomState
import com.gerd.domain.symptom.repository.SymptomRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.ZoneId

@Component
@Transactional(readOnly = true)
class RecommendationDataSource(
    private val foodRepository: FoodRepository,
    private val foodCategoryMapRepository: FoodCategoryMapRepository,
    private val foodTriggerRepository: FoodTriggerRepository,
    private val foodAllergenRepository: FoodAllergenRepository,
    private val foodIngredientRepository: FoodIngredientRepository,
    private val userTriggerRepository: UserTriggerRepository,
    private val userAllergenRepository: UserAllergenRepository,
    private val mealFoodRepository: MealFoodRepository,
    private val symptomRepository: SymptomRepository,
) {
    fun loadUserSignals(userId: Long) =
        UserSignals(
            triggerTags = userTriggerRepository.findTriggerLabelsByUserId(userId).map { it.code }.toSet(),
            allergyTags = userAllergenRepository.findAllergensByUserId(userId).map { it.code }.toSet(),
        )

    fun loadRecentRecords(
        userId: Long,
        since: Instant,
    ): List<RecordedFood> {
        val mealFoods =
            mealFoodRepository.findByUser_IdAndEatenAtAfterOrderByEatenAtDesc(userId, since.atZone(SEOUL).toLocalDateTime())
        if (mealFoods.isEmpty()) return emptyList()

        val featuresByFoodId = featuresOf(mealFoods.map { it.foodId }.toSet())
        val statesByMealRecordId =
            symptomRepository
                .findByMealRecordIdIn(mealFoods.map { requireNotNull(it.mealRecord.id) }.distinct())
                .groupBy({ it.mealRecordId }, { it.symptomState })

        return mealFoods.map {
            RecordedFood(
                foodId = it.foodId,
                features = featuresByFoodId[it.foodId] ?: FoodFeatures(),
                recordedAt = it.eatenAt.atZone(SEOUL).toInstant(),
                state = resolveMealState(statesByMealRecordId[it.mealRecord.id].orEmpty()),
            )
        }
    }

    fun loadRecentSymptoms(
        userId: Long,
        since: Instant,
    ): List<SymptomSignal> =
        symptomRepository
            .findByUser_IdAndOccurredAtAfter(userId, since.atZone(SEOUL).toLocalDateTime())
            .mapNotNull {
                val level =
                    when (it.symptomState) {
                        SymptomState.SEVERE -> SymptomLevel.SEVERE
                        SymptomState.UNCOMFORTABLE -> SymptomLevel.UNCOMFORTABLE
                        else -> return@mapNotNull null
                    }
                SymptomSignal(level, it.occurredAt.atZone(SEOUL).toInstant())
            }

    fun loadCandidates(): List<CandidateFood> {
        val foods = foodRepository.findBySourceInAndVisibility(listOf(FoodSource.SEED, FoodSource.CURATED), FoodVisibility.PUBLIC)
        val featuresByFoodId = featuresOf(foods.map { requireNotNull(it.id) }.toSet())
        return foods.map {
            val foodId = requireNotNull(it.id)
            CandidateFood(foodId, featuresByFoodId[foodId] ?: FoodFeatures())
        }
    }

    private fun featuresOf(foodIds: Set<Long>): Map<Long, FoodFeatures> {
        if (foodIds.isEmpty()) return emptyMap()

        val categories = foodCategoryMapRepository.findCategoryViewsByFoodIds(foodIds).groupBy({ it.foodId }, { it.code })
        val triggers = foodTriggerRepository.findTagCodesByFoodIdIn(foodIds).groupBy({ it.foodId }, { it.code })
        val allergens = foodAllergenRepository.findTagCodesByFoodIdIn(foodIds).groupBy({ it.foodId }, { it.code })
        val ingredients = foodIngredientRepository.findTagCodesByFoodIdIn(foodIds).groupBy({ it.foodId }, { it.code })

        return foodIds.associateWith {
            FoodFeatures(
                categoryCode = categories[it]?.firstOrNull(),
                attributes = ingredients[it].orEmpty().map { code -> if (code.contains(':')) code else "ingredient:$code" }.toSet(),
                triggerTags = triggers[it].orEmpty().toSet(),
                allergenTags = allergens[it].orEmpty().toSet(),
            )
        }
    }

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

        internal fun resolveMealState(states: Collection<SymptomState>): MealState? =
            when {
                states.any { it == SymptomState.UNCOMFORTABLE || it == SymptomState.SEVERE } -> MealState.UNCOMFORTABLE
                states.any { it == SymptomState.COMFORTABLE || it == SymptomState.GOOD } -> MealState.COMFORTABLE
                else -> null
            }
    }
}
