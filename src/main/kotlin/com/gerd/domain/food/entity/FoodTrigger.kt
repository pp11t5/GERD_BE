package com.gerd.domain.food.entity

import com.gerd.domain.food.entity.enums.TriggerReviewStatus
import com.gerd.domain.food.entity.id.FoodTriggerId
import com.gerd.global.common.entity.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.MapsId
import jakarta.persistence.Table
import org.hibernate.annotations.ColumnDefault

// food ↔ trigger_label M:N 조인 (한 음식이 가진 역류 유발 요인)
@Entity
@Table(name = "food_triggers")
class FoodTrigger(
    @MapsId("foodId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "food_id", nullable = false)
    val food: Food,
    @MapsId("triggerLabelId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trigger_label_id", nullable = false)
    val triggerLabel: TriggerLabel,
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'REVIEWED'")
    @Column(name = "review_status", nullable = false, length = 20)
    val reviewStatus: TriggerReviewStatus = TriggerReviewStatus.REVIEWED,
    @EmbeddedId
    val id: FoodTriggerId = FoodTriggerId(),
) : BaseEntity()
