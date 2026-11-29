package com.gerd.domain.recommendation.service

import com.gerd.domain.auth.entity.User
import com.gerd.domain.food.entity.Food
import com.gerd.domain.food.entity.FoodIngredient
import com.gerd.domain.food.entity.enums.FoodSource
import com.gerd.domain.food.entity.enums.FoodVisibility
import com.gerd.domain.food.repository.FoodIngredientRepository
import com.gerd.domain.food.repository.FoodRepository
import com.gerd.domain.recommendation.engine.SymptomLevel
import com.gerd.domain.symptom.entity.Symptom
import com.gerd.domain.symptom.entity.enums.SymptomState
import com.gerd.domain.symptom.repository.SymptomRepository
import com.gerd.global.config.QuerydslTestConfig
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import java.time.Instant
import java.time.LocalDateTime

@ActiveProfiles("test")
@DataJpaTest
@Import(QuerydslTestConfig::class, RecommendationDataSource::class)
class RecommendationDataSourceTest
    @Autowired
    constructor(
        private val dataSource: RecommendationDataSource,
        private val foodRepository: FoodRepository,
        private val foodIngredientRepository: FoodIngredientRepository,
        private val symptomRepository: SymptomRepository,
        private val em: EntityManager,
    ) {
        private val sinceTime = Instant.parse("2026-11-15T00:00:00Z")

        private fun saveUser(email: String) = User(email = email, nickname = email.substringBefore("@")).also { em.persist(it) }

        private fun saveSymptom(
            user: User,
            state: SymptomState,
            at: LocalDateTime,
            mealRecordId: Long? = null,
        ) = symptomRepository.save(Symptom(user, state, emptySet(), at, mealRecordId))

        @Test
        fun `식사와 연결되지 않은 증상도 수준별로 읽는다`() {
            val user = saveUser("a@test.com")
            saveSymptom(user, SymptomState.SEVERE, LocalDateTime.of(2026, 11, 28, 22, 0))
            saveSymptom(user, SymptomState.UNCOMFORTABLE, LocalDateTime.of(2026, 11, 27, 9, 0), mealRecordId = 99L)
            em.flush()

            val result = dataSource.loadRecentSymptoms(requireNotNull(user.id), sinceTime)

            assertThat(result.map { it.level }).containsExactlyInAnyOrder(SymptomLevel.SEVERE, SymptomLevel.UNCOMFORTABLE)
        }

        @Test
        fun `편안한 증상과 기간 밖 증상 다른 사용자의 증상은 읽지 않는다`() {
            val user = saveUser("a@test.com")
            val other = saveUser("b@test.com")
            saveSymptom(user, SymptomState.COMFORTABLE, LocalDateTime.of(2026, 11, 28, 9, 0))
            saveSymptom(user, SymptomState.SEVERE, LocalDateTime.of(2026, 11, 1, 9, 0))
            saveSymptom(other, SymptomState.SEVERE, LocalDateTime.of(2026, 11, 28, 9, 0))
            em.flush()

            assertThat(dataSource.loadRecentSymptoms(requireNotNull(user.id), sinceTime)).isEmpty()
        }

        private fun saveFood(
            name: String,
            source: FoodSource = FoodSource.SEED,
            visibility: FoodVisibility = FoodVisibility.PUBLIC,
        ) = requireNotNull(foodRepository.save(Food(name = name, source = source, visibility = visibility)).id)

        @Test
        fun `후보 음식의 재료를 ingredient 속성으로 읽는다`() {
            val chickenPorridge = saveFood("닭죽")
            foodIngredientRepository.save(FoodIngredient(chickenPorridge, "닭고기"))
            foodIngredientRepository.save(FoodIngredient(chickenPorridge, "쌀"))

            val candidate = dataSource.loadCandidates().single { it.foodId == chickenPorridge }

            assertThat(candidate.features.attributes).containsExactlyInAnyOrder("ingredient:닭고기", "ingredient:쌀")
        }

        @Test
        fun `영양 속성 코드는 접두사를 그대로 두고 속성으로 읽는다`() {
            val id = saveFood("튀김우동")
            foodIngredientRepository.save(FoodIngredient(id, "밀가루"))
            foodIngredientRepository.save(FoodIngredient(id, "nutrient:high_satfat"))

            val candidate = dataSource.loadCandidates().single { it.foodId == id }

            assertThat(candidate.features.attributes).containsExactlyInAnyOrder("ingredient:밀가루", "nutrient:high_satfat")
        }

        @Test
        fun `재료 정보가 없는 후보는 속성이 비어 있다`() {
            val id = saveFood("정체불명")

            val candidate = dataSource.loadCandidates().single { it.foodId == id }

            assertThat(candidate.features.attributes).isEmpty()
        }

        @Test
        fun `후보는 공개 카탈로그 음식만 포함한다`() {
            val curated = saveFood("공개 큐레이션", FoodSource.CURATED)
            val privateUser = saveFood("비공개 유저 음식", FoodSource.USER, FoodVisibility.PRIVATE)

            val ids = dataSource.loadCandidates().map { it.foodId }

            assertThat(ids).contains(curated)
            assertThat(ids).doesNotContain(privateUser)
        }

        @Test
        fun `공개여도 유저 음식은 후보에서 제외한다`() {
            val publicUserFood = saveFood("공개 유저 음식", FoodSource.USER, FoodVisibility.PUBLIC)

            assertThat(dataSource.loadCandidates().map { it.foodId }).doesNotContain(publicUserFood)
        }

        @Test
        fun `카탈로그 음식이어도 비공개면 후보에서 제외한다`() {
            val privateSeed = saveFood("비공개 시드 음식", FoodSource.SEED, FoodVisibility.PRIVATE)

            assertThat(dataSource.loadCandidates().map { it.foodId }).doesNotContain(privateSeed)
        }
    }
