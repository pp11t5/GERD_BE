package com.gerd.domain.recommendation.engine

import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant

data class SuggestedTrigger(
    val code: String,
    val uncomfortableCount: Int,
    val comfortableCount: Int,
)

@Component
class TriggerSuggester {
    fun suggest(
        user: UserSignals,
        records: List<RecordedFood>,
        now: Instant,
        config: EngineConfig,
    ): List<SuggestedTrigger> {
        val windowStart = now.minus(Duration.ofDays(config.lookbackDays))
        val withState = records.filter { it.state != null && !it.recordedAt.isBefore(windowStart) }
        val codes = withState.flatMap { it.features.triggerTags }.toSet() - user.triggerTags

        return codes
            .map { code ->
                val matching = withState.filter { code in it.features.triggerTags }
                SuggestedTrigger(
                    code = code,
                    uncomfortableCount = matching.count { it.state == MealState.UNCOMFORTABLE },
                    comfortableCount = matching.count { it.state == MealState.COMFORTABLE },
                )
            }.filter {
                it.uncomfortableCount >= config.suggestMinCount &&
                    it.uncomfortableCount.toDouble() / (it.uncomfortableCount + it.comfortableCount) >= config.suggestMinShare
            }.sortedWith(compareByDescending<SuggestedTrigger> { it.uncomfortableCount }.thenBy { it.code })
    }
}
