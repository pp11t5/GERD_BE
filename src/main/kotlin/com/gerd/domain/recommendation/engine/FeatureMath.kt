package com.gerd.domain.recommendation.engine

import java.time.Instant
import kotlin.math.sqrt

internal typealias FeatureVector = Map<String, Double>

internal const val ATTRIBUTE_PREFIX = "attr:"

internal fun featureVector(
    features: FoodFeatures,
    config: EngineConfig,
): FeatureVector =
    buildMap {
        features.categoryCode?.let { put("category:$it", 1.0) }
        features.attributes.forEach { put("attr:$it", config.tagWeights[it] ?: 1.0) }
    }

internal fun recordVector(
    features: FoodFeatures,
    config: EngineConfig,
): FeatureVector {
    val vector = featureVector(features, config).toMutableMap()
    val similar = features.categoryCode?.let { config.categorySimilarity[it] }.orEmpty()
    similar.forEach { (category, weight) -> vector.merge("category:$category", weight, ::maxOf) }
    return vector
}

internal fun attributeVector(vector: FeatureVector): FeatureVector = vector.filterKeys { it.startsWith(ATTRIBUTE_PREFIX) }

internal fun cosine(
    a: FeatureVector,
    b: FeatureVector,
): Double {
    val dot = a.entries.sumOf { (dimension, value) -> value * (b[dimension] ?: 0.0) }
    val norm = sqrt(a.values.sumOf { it * it }) * sqrt(b.values.sumOf { it * it })
    return if (norm == 0.0) 0.0 else dot / norm
}

internal fun situationMultipliers(
    now: Instant,
    config: EngineConfig,
): Map<String, Double> =
    if (config.isLateNight(now)) {
        config.lateNightDimensions.associateWith {
            config.lateNightRiskMultiplier
        }
    } else {
        emptyMap()
    }
