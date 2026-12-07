package com.gerd.domain.inquiry.entity

import com.gerd.domain.auth.entity.User
import com.gerd.global.common.entity.BaseTimeEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table

@Entity
@Table(name = "inquiries")
class Inquiry(
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    val type: InquiryType,

    @Column(nullable = false, columnDefinition = "TEXT")
    val content: String,

    @Column(length = 254)
    val email: String?,

    @Column(name = "image_keys", columnDefinition = "TEXT")
    val imageKeys: String? = null,

    @Column(nullable = false) var answered: Boolean = false,
    @Column(nullable = false) var resolved: Boolean = false,

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "inquiry_id")
    val id: Long? = null,
) : BaseTimeEntity()
