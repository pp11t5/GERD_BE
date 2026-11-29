package com.gerd.domain.recommendation.engine

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.random.Random

// 페르소나 시뮬레이션 표 생성기 — 평소 테스트에서는 실행되지 않고 SIM_CATALOG 지정 시에만 동작
@EnabledIfEnvironmentVariable(named = "SIM_CATALOG", matches = ".+")
class PersonaSimulationReport {
    private val now = Instant.parse("2026-11-29T00:00:00Z")
    private val engine = RecommendationEngine()

    private data class SimFood(
        val id: Long,
        val name: String,
        val category: String?,
        val triggers: Set<String>,
        val allergens: Set<String>,
        val ingredients: Set<String> = emptySet(),
    ) {
        val attributes get() = ingredients.map { if (it.contains(':')) it else "ingredient:$it" }.toSet()
    }

    private data class Rec(
        val food: SimFood,
        val daysAgo: Long,
        val state: MealState?,
    )

    private data class Persona(
        val no: Int,
        val group: String,
        val title: String,
        val user: UserSignals,
        val records: List<Rec>,
        val symptoms: List<SymptomSignal> = emptyList(),
    )

    private val categoryNames = linkedMapOf<String, String>()
    private val triggerNames = linkedMapOf<String, String>()
    private val allergenNames = linkedMapOf<String, String>()
    private val foods = mutableListOf<SimFood>()

    private val similarityDraft =
        mapOf(
            "rice_porridge" to mapOf("soup_stew" to 0.5, "steam_boil" to 0.3),
            "noodles" to mapOf("soup_stew" to 0.4, "stirfry_braise" to 0.3),
            "bread_bakery" to mapOf("snack_dessert" to 0.5),
            "soup_stew" to mapOf("rice_porridge" to 0.5, "noodles" to 0.4, "steam_boil" to 0.3),
            "grilled_jeon" to mapOf("stirfry_braise" to 0.5, "fried" to 0.4, "steam_boil" to 0.3),
            "fried" to mapOf("grilled_jeon" to 0.4),
            "stirfry_braise" to mapOf("grilled_jeon" to 0.5, "steam_boil" to 0.4),
            "steam_boil" to mapOf("stirfry_braise" to 0.4, "soup_stew" to 0.3, "rice_porridge" to 0.3),
            "sashimi_sushi" to mapOf("salad_vegetable" to 0.3, "rice_porridge" to 0.2),
            "salad_vegetable" to mapOf("fruit" to 0.4, "steam_boil" to 0.2),
            "snack_dessert" to mapOf("bread_bakery" to 0.5, "fruit" to 0.3),
            "fruit" to mapOf("salad_vegetable" to 0.4, "snack_dessert" to 0.3),
        )

    @Test
    fun `페르소나 시뮬레이션 표를 생성한다`() {
        loadCatalog(File(System.getenv("SIM_CATALOG")))
        System.getenv("SIM_INGREDIENTS")?.let { loadIngredients(File(it)) }
        val personas = buildPersonas()
        val outPath = System.getenv("SIM_OUT") ?: "docs/recommendation-simulation.md"
        File(outPath).apply { parentFile?.mkdirs() }.writeText(render(personas))
    }

    private fun loadIngredients(file: File) {
        val byFood =
            file
                .readLines()
                .drop(1)
                .map { it.split(CSV_COMMA) }
                .filter { it.size >= 3 }
                .groupBy({ it[0].toLong() }, { it[2].trim('"') })
        foods.replaceAll { it.copy(ingredients = byFood[it.id].orEmpty().toSet()) }
    }

    private fun batchim(word: String): Int {
        val last = word.last()
        return if (last in '가'..'힣') (last - '가') % JONGSUNG_COUNT else 0
    }

    private fun eulReul(word: String) = if (batchim(word) != 0) "을" else "를"

    private fun eunNeun(word: String) = if (batchim(word) != 0) "은" else "는"

    private fun roEuro(word: String) = if (batchim(word) == 0 || batchim(word) == RIEUL) "로" else "으로"

    private fun loadCatalog(file: File) {
        var section = ""
        file.readLines().forEach { line ->
            when {
                line == "##MASTER" || line == "##FOODS" -> {
                    section = line
                }

                section == "##MASTER" && line.count { it == '|' } == 2 -> {
                    val (kind, code, display) = line.split("|")
                    when (kind) {
                        "category" -> categoryNames[code] = display
                        "trigger" -> triggerNames[code] = display
                        "allergen" -> allergenNames[code] = display
                    }
                }

                section == "##FOODS" && line.count { it == '|' } == 4 -> {
                    val (id, name, cats, triggers, allergens) = line.split("|")
                    foods +=
                        SimFood(
                            id = id.toLong(),
                            name = name,
                            category = cats.split(",").firstOrNull { it.isNotBlank() },
                            triggers = triggers.split(",").filter { it.isNotBlank() }.toSet(),
                            allergens = allergens.split(",").filter { it.isNotBlank() }.toSet(),
                        )
                }
            }
        }
    }

    private fun buildPersonas(): List<Persona> {
        val random = Random(42)
        val categories = categoryNames.keys.toList()
        val used = mutableListOf<Persona>()

        fun pick(
            predicate: (SimFood) -> Boolean,
            count: Int,
            taken: Set<Long> = emptySet(),
        ): List<SimFood> = foods.filter { predicate(it) && it.id !in taken }.shuffled(random).take(count)

        fun add(
            group: String,
            title: String,
            user: UserSignals,
            records: List<Rec>,
            symptoms: List<SymptomSignal> = emptyList(),
        ) {
            used += Persona(used.size + 1, group, title, user, records, symptoms)
        }

        categories.forEach { category ->
            val picked = pick({ it.category == category }, 3)
            add(
                "A",
                "${categoryNames[category]}${eulReul(categoryNames.getValue(category))} 편안하게 먹는 사용자",
                UserSignals(),
                picked.mapIndexed { index, food -> Rec(food, listOf(1L, 3L, 6L)[index], MealState.COMFORTABLE) },
            )
        }

        categories.forEachIndexed { index, category ->
            val bad = categories[(index + 1) % categories.size]
            val good = pick({ it.category == category }, 2)
            val worse = pick({ it.category == bad }, 1)
            add(
                "B",
                "${categoryNames[category]}${eunNeun(categoryNames.getValue(category))} 편안, " +
                    "${categoryNames[bad]}${eunNeun(categoryNames.getValue(bad))} 불편",
                UserSignals(),
                good.mapIndexed { i, food -> Rec(food, listOf(2L, 5L)[i], MealState.COMFORTABLE) } +
                    worse.map { Rec(it, 3, MealState.UNCOMFORTABLE) },
            )
        }

        triggerNames.keys.forEach { trigger ->
            val bad = pick({ trigger in it.triggers }, 2)
            val good = pick({ trigger !in it.triggers && it.category != null }, 2)
            add(
                "C",
                "${triggerNames[trigger]}에 민감한 사용자",
                UserSignals(triggerTags = setOf(trigger)),
                bad.mapIndexed { i, food -> Rec(food, listOf(2L, 4L)[i], MealState.UNCOMFORTABLE) } +
                    good.mapIndexed { i, food -> Rec(food, listOf(1L, 6L)[i], MealState.COMFORTABLE) },
            )
        }

        allergenNames.keys.forEach { allergen ->
            val safe = pick({ it.allergens.isNotEmpty() && allergen !in it.allergens }, 3)
            add(
                "D",
                "${allergenNames[allergen]} 알레르기 사용자",
                UserSignals(allergyTags = setOf(allergen)),
                safe.mapIndexed { i, food -> Rec(food, listOf(1L, 3L, 5L)[i], MealState.COMFORTABLE) },
            )
        }

        repeat(5) {
            val picked = pick({ it.category != null }, 3)
            add("E", "식후 상태를 기록하지 않은 사용자", UserSignals(), picked.mapIndexed { i, f -> Rec(f, (i + 1).toLong() * 2, null) })
        }

        add("F", "식사 기록이 없는 사용자", UserSignals(), emptyList())

        repeat(10) {
            val (oldCategory, newCategory) = categories.shuffled(random).take(2)
            val old = pick({ it.category == oldCategory }, 2)
            val recent = pick({ it.category == newCategory }, 2)
            add(
                "G",
                "${categoryNames[oldCategory]}에서 ${categoryNames[newCategory]}${roEuro(categoryNames.getValue(newCategory))} 취향이 바뀐 사용자",
                UserSignals(),
                old.mapIndexed { i, f -> Rec(f, 40L + i, MealState.COMFORTABLE) } +
                    recent.mapIndexed { i, f -> Rec(f, 1L + i, MealState.COMFORTABLE) },
            )
        }

        repeat(26) {
            val chosen = categories.shuffled(random).take(2 + random.nextInt(2))
            val triggers =
                triggerNames.keys
                    .shuffled(random)
                    .take(random.nextInt(3))
                    .toSet()
            val allergies =
                if (random.nextBoolean()) {
                    allergenNames.keys
                        .shuffled(random)
                        .take(1)
                        .toSet()
                } else {
                    emptySet()
                }
            val records =
                chosen.flatMapIndexed { ci, category ->
                    pick({ it.category == category }, 2).mapIndexed { i, food ->
                        val roll = random.nextInt(10)
                        val state =
                            when {
                                roll < 6 -> MealState.COMFORTABLE
                                roll < 8 -> MealState.UNCOMFORTABLE
                                else -> null
                            }
                        Rec(food, 1L + ci * 7 + i * 3 + random.nextInt(3), state)
                    }
                }
            add("H", "여러 조건이 섞인 사용자", UserSignals(triggers, allergies), records)
        }

        categories.forEach { category ->
            val picked = pick({ it.category == category }, 2)
            add(
                "I",
                "${categoryNames[category]}에서만 불편을 겪은 사용자",
                UserSignals(),
                picked.mapIndexed { i, f -> Rec(f, 2L + i * 2, MealState.UNCOMFORTABLE) },
            )
        }
        symptomPatterns.forEach { (patternName, symptoms) ->
            listOf("fried", "bread_bakery", "stirfry_braise").forEach { category ->
                val picked = pick({ it.category == category }, 3)
                add(
                    "J",
                    "${categoryNames[category]}${eulReul(categoryNames.getValue(category))} 편안하게 먹고 $patternName 사용자",
                    UserSignals(),
                    picked.mapIndexed { index, food -> Rec(food, listOf(1L, 3L, 6L)[index], MealState.COMFORTABLE) },
                    symptoms,
                )
            }
        }
        return used
    }

    private val symptomPatterns =
        listOf(
            "어제 심각한 증상이 있었던" to listOf(SymptomSignal(SymptomLevel.SEVERE, now.minus(20, ChronoUnit.HOURS))),
            "사흘 전 불편했던" to listOf(SymptomSignal(SymptomLevel.UNCOMFORTABLE, now.minus(3, ChronoUnit.DAYS))),
            "최근 심각한 증상이 잦은" to (1..5).map { SymptomSignal(SymptomLevel.SEVERE, now.minus(it * 6L, ChronoUnit.HOURS)) },
        )

    private fun run(
        persona: Persona,
        config: EngineConfig,
        withSymptoms: Boolean = true,
    ): RecommendationResult =
        engine.recommend(
            RecommendationInput(
                user = persona.user,
                recentRecords =
                    persona.records.map {
                        RecordedFood(
                            it.food.id,
                            FoodFeatures(it.food.category, it.food.attributes, it.food.triggers, it.food.allergens),
                            now.minus(it.daysAgo, ChronoUnit.DAYS),
                            it.state,
                        )
                    },
                candidates = foods.map { CandidateFood(it.id, FoodFeatures(it.category, it.attributes, it.triggers, it.allergens)) },
                now = now,
                config = config,
                recentSymptoms = if (withSymptoms) persona.symptoms else emptyList(),
            ),
        )

    private fun warnings(
        persona: Persona,
        result: RecommendationResult,
    ): List<String> {
        val byId = foods.associateBy { it.id }
        val badIngredients =
            persona.records
                .filter { it.state == MealState.UNCOMFORTABLE }
                .flatMap { it.food.ingredients }
                .toSet() -
                persona.records
                    .filter { it.state == MealState.COMFORTABLE }
                    .flatMap { it.food.ingredients }
                    .toSet()
        val picked = result.recommendations.mapNotNull { byId[it.foodId] }
        return buildList {
            if (picked.any { it.triggers.any { t -> t in persona.user.triggerTags } }) add("트리거 포함")
            if (picked.any { it.allergens.any { a -> a in persona.user.allergyTags } }) add("알레르겐 위반")
            if (picked.any { it.ingredients.any { i -> i in badIngredients } }) add("불편 재료 포함")
            if (result.profileStatus != RecommendationProfileStatus.NO_RECORD && picked.size < 4) add("추천 ${picked.size}개")
        }
    }

    private fun recordText(persona: Persona): String =
        if (persona.records.isEmpty()) {
            "-"
        } else {
            persona.records.joinToString("<br>") {
                val state =
                    when (it.state) {
                        MealState.COMFORTABLE -> "편안"
                        MealState.UNCOMFORTABLE -> "불편"
                        null -> "상태없음"
                    }
                "${it.food.name}(${categoryNames[it.food.category] ?: "분류없음"}·$state·${it.daysAgo}일 전)${ingredientText(it.food)}"
            }
        }

    private fun userText(persona: Persona): String {
        val parts =
            listOfNotNull(
                persona.user.triggerTags
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString(",") { "트리거:${triggerNames[it]}" },
                persona.user.allergyTags
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString(",") { "알레르기:${allergenNames[it]}" },
                persona.symptoms
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString(
                        ",",
                    ) { "증상:${if (it.level == SymptomLevel.SEVERE) "심각" else "불편"} ${ChronoUnit.HOURS.between(it.occurredAt, now)}시간 전" },
            )
        return if (parts.isEmpty()) "-" else parts.joinToString("<br>")
    }

    private fun resultText(
        result: RecommendationResult,
        warn: List<String>,
    ): String {
        val byId = foods.associateBy { it.id }
        val lines =
            result.recommendations.map {
                val food = byId.getValue(it.foodId)
                val reasons = it.reasonCodes.joinToString("·") { code -> reasonName(code) }
                "${it.rank}. ${food.name}(${categoryNames[food.category] ?: "분류없음"})${ingredientText(food)}" +
                    if (reasons.isEmpty()) "" else " [$reasons]"
            }
        val body = if (lines.isEmpty()) "(없음)" else lines.joinToString("<br>")
        return if (warn.isEmpty()) body else "$body<br>⚠ ${warn.joinToString(", ")}"
    }

    private fun ingredientText(food: SimFood) = if (food.ingredients.isEmpty()) "" else "{${food.ingredients.sorted().joinToString("·")}}"

    private fun reasonName(code: ReasonCode) =
        when (code) {
            ReasonCode.GENTLE_COOKING -> "순한 조리법"
            ReasonCode.LOW_RISK -> "위험 요소 적음"
            ReasonCode.SAME_CATEGORY -> "같은 카테고리"
            ReasonCode.SIMILAR_CATEGORY -> "유사 카테고리"
            ReasonCode.SHARED_ATTRIBUTE -> "공통 속성"
            ReasonCode.RECENT_PREFERENCE -> "최근 선호"
        }

    private fun render(personas: List<Persona>): String {
        val configA = EngineConfig()
        val configB = EngineConfig(categorySimilarity = similarityDraft)
        val rows =
            personas.map { persona ->
                val a = run(persona, configA)
                val b = run(persona, configB)
                Triple(persona, a to warnings(persona, a), b to warnings(persona, b))
            }
        val warnA = rows.count { it.second.second.isNotEmpty() }
        val warnB = rows.count { it.third.second.isNotEmpty() }
        val differ =
            rows.count { r ->
                r.second.first.recommendations
                    .map { it.foodId } !=
                    r.third.first.recommendations
                        .map { it.foodId }
            }
        val short = { index: Int ->
            rows.count { r ->
                (
                    if (index ==
                        0
                    ) {
                        r.second
                    } else {
                        r.third
                    }
                ).first.let { it.profileStatus != RecommendationProfileStatus.NO_RECORD && it.recommendations.size < 4 }
            }
        }

        return buildString {
            appendLine("# 홈 추천 페르소나 시뮬레이션")
            appendLine()
            appendLine("가상 사용자 ${personas.size}명에게 실제 음식 카탈로그(운영 DB 기준 ${foods.size}개)를 돌려서 추천 결과를 표로 모았다. 온라인 A/B 대신 사람이 직접 보고 판정하는 용도다.")
            appendLine()
            appendLine("## 읽는 법")
            appendLine()
            appendLine("- A는 현재 기본 설정이다. 같은 카테고리와 공통 태그만 본다.")
            appendLine("- B는 유사 카테고리 가중치 초안을 켠 설정이다. 가중치는 임의로 잡은 초안이고 검수 전이다.")
            appendLine("- 재료는 음식 이름 규칙과 레시피 CSV(이름이 정확히 일치하는 일부)에서 뽑았다. 이름 규칙 기반이라 검수 전이다.")
            appendLine("- 재료를 알 수 없는 후보는 속성 누락 감점이 붙는다. 맛·조리 속성 데이터는 아직 없다.")
            appendLine("- 음식 옆 대괄호 안은 재료다. 재료가 없으면 표시하지 않는다.")
            appendLine("- ⚠는 자동 점검에 걸린 항목이다. 트리거 포함, 알레르겐 위반, 불편했던 재료 포함, 추천 4개 미만을 본다.")
            appendLine("- 판정 칸에는 ○(적절) △(애매) ×(부적절)을 적고 메모에 이유를 남기면 된다.")
            appendLine()
            appendLine("## 요약")
            appendLine()
            appendLine("| 항목 | A(기본) | B(유사 카테고리 초안) |")
            appendLine("|---|---|---|")
            appendLine("| 자동 경고가 걸린 사용자 | ${warnA}명 | ${warnB}명 |")
            appendLine("| 추천이 4개 미만인 사용자 | ${short(0)}명 | ${short(1)}명 |")
            appendLine("| A와 B의 추천 목록이 다른 사용자 | ${differ}명 | - |")
            appendLine()
            appendLine("## 카탈로그 현황")
            appendLine()
            appendLine("| 항목 | 개수 |")
            appendLine("|---|---|")
            appendLine("| 전체 음식 | ${foods.size} |")
            appendLine("| 카테고리가 있는 음식 | ${foods.count { it.category != null }} |")
            appendLine("| 트리거 정보가 있는 음식 | ${foods.count { it.triggers.isNotEmpty() }} |")
            appendLine("| 알레르겐 정보가 있는 음식 | ${foods.count { it.allergens.isNotEmpty() }} |")
            appendLine()
            appendLine("| 카테고리 | 음식 수 |")
            appendLine("|---|---|")
            categoryNames.forEach { (code, name) -> appendLine("| $name | ${foods.count { it.category == code }} |") }
            appendLine()
            appendLine("## 시뮬레이션 결과")
            appendLine()
            appendLine("| # | 그룹 | 사용자 | 신호 | 식사 기록 | 프로필 | A 추천 | B 추천 | 판정 | 메모 |")
            appendLine("|---|---|---|---|---|---|---|---|---|---|")
            rows.forEach { (persona, a, b) ->
                appendLine(
                    "| ${persona.no} | ${persona.group} | ${persona.title} | ${userText(
                        persona,
                    )} | ${recordText(persona)} | ${a.first.profileStatus} | " +
                        "${resultText(a.first, a.second)} | ${resultText(b.first, b.second)} |  |  |",
                )
            }
            appendSymptomEffect(personas, configA)
        }
    }

    private fun riskyCount(result: RecommendationResult): Int {
        val byId = foods.associateBy { it.id }
        return result.recommendations.count { rec ->
            byId[rec.foodId]?.let { it.triggers.isNotEmpty() || it.attributes.any { a -> a.startsWith("nutrient:") } } == true
        }
    }

    private fun StringBuilder.appendSymptomEffect(
        personas: List<Persona>,
        config: EngineConfig,
    ) {
        val symptomPersonas = personas.filter { it.symptoms.isNotEmpty() }
        if (symptomPersonas.isEmpty()) return
        val byId = foods.associateBy { it.id }
        val pairs = symptomPersonas.map { it to (run(it, config, withSymptoms = false) to run(it, config)) }
        appendLine()
        appendLine("## 증상 기록 효과")
        appendLine()
        appendLine("같은 사용자에게 증상 기록이 없을 때와 있을 때의 A 추천을 비교한다. 위험 음식은 트리거 태그나 영양 위험(포화지방·나트륨·당)이 붙은 추천이다.")
        appendLine()
        appendLine(
            "- 위험 음식 수 합계: 증상 없음 ${pairs.sumOf { riskyCount(it.second.first) }}개, 증상 있음 ${pairs.sumOf { riskyCount(it.second.second) }}개",
        )
        appendLine(
            "- 추천 목록이 달라진 사용자: ${pairs.count { (_, r) ->
                r.first.recommendations.map { it.foodId } != r.second.recommendations.map { it.foodId }
            }}명 / ${pairs.size}명",
        )
        appendLine()
        appendLine("| # | 사용자 | 신호 | 증상 없을 때 추천 | 증상 있을 때 추천 | 위험 음식 수 |")
        appendLine("|---|---|---|---|---|---|")
        pairs.forEach { (persona, r) ->
            val text = { result: RecommendationResult ->
                result.recommendations.joinToString("<br>") { "${it.rank}. ${byId.getValue(it.foodId).name}" }.ifEmpty { "(없음)" }
            }
            appendLine(
                "| ${persona.no} | ${persona.title} | ${userText(persona)} | ${text(r.first)} | ${text(r.second)} | " +
                    "${riskyCount(r.first)} → ${riskyCount(r.second)} |",
            )
        }
    }

    companion object {
        private const val JONGSUNG_COUNT = 28
        private val CSV_COMMA = Regex(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)")
        private const val RIEUL = 8
    }
}
