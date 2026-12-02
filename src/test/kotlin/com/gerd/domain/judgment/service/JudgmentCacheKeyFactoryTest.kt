package com.gerd.domain.judgment.service

import com.gerd.domain.judgment.dto.JudgmentContext
import com.gerd.domain.judgment.dto.LlmInputSnapshotDTO.TagDTO
import com.gerd.domain.judgment.dto.enums.SymptomSensitivity
import com.gerd.global.fixture.FoodFixture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class JudgmentCacheKeyFactoryTest {

    private val snapshotFactory = JudgmentSnapshotFactory()
    private val keyFactory = JudgmentCacheKeyFactory()

    private fun context(
        userTriggers: List<TagDTO> = listOf(TagDTO("caffeine", "카페인"), TagDTO("spicy", "매운 음식")),
        userAllergens: List<TagDTO> = emptyList(),
        sensitivity: SymptomSensitivity = SymptomSensitivity.LOW,
    ) = JudgmentContext(
        food = FoodFixture.food(name = "아메리카노"),
        category = "beverage",
        foodTriggers = listOf(TagDTO("caffeine", "카페인")),
        foodAllergens = emptyList(),
        userTriggers = userTriggers,
        userAllergens = userAllergens,
        symptomCodes = listOf("heartburn_reflux"),
        symptomSensitivity = sensitivity,
    )

    @Test
    fun `같은 컨텍스트면 리스트 순서가 달라도 같은 키가 나온다`() {
        val key1 = keyFactory.createKey(
            1L,
            snapshotFactory.create(context(userTriggers = listOf(TagDTO("caffeine", "카페인"), TagDTO("spicy", "매운 음식")))),
        )
        val key2 = keyFactory.createKey(
            1L,
            snapshotFactory.create(context(userTriggers = listOf(TagDTO("spicy", "매운 음식"), TagDTO("caffeine", "카페인")))),
        )

        assertThat(key1).isEqualTo(key2)
    }

    @Test
    fun `입력 스냅샷이 달라지면 키가 달라진다(자연 무효화)`() {
        val base = keyFactory.createKey(1L, snapshotFactory.create(context()))
        val changed = keyFactory.createKey(1L, snapshotFactory.create(context(userAllergens = listOf(TagDTO("milk", "우유")))))

        assertThat(base).isNotEqualTo(changed)
    }

    @Test
    fun `증상 민감도 구간이 달라지면 키가 달라진다`() {
        val low = keyFactory.createKey(1L, snapshotFactory.create(context(sensitivity = SymptomSensitivity.LOW)))
        val high = keyFactory.createKey(1L, snapshotFactory.create(context(sensitivity = SymptomSensitivity.HIGH)))

        assertThat(low).isNotEqualTo(high)
    }

    @Test
    fun `같은 스냅샷이라도 foodId가 다르면 키가 다르다`() {
        val snapshot = snapshotFactory.create(context())

        assertThat(keyFactory.createKey(1L, snapshot)).isNotEqualTo(keyFactory.createKey(2L, snapshot))
    }

    @Test
    fun `키에 캐시 계약 버전을 포함한다`() {
        val key = keyFactory.createKey(1L, snapshotFactory.create(context()))

        assertThat(key).startsWith("${JudgmentCacheKeyFactory.CACHE_KEY_VERSION}:food:")
    }
}
