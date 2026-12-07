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
import java.time.LocalDateTime

@Entity
@Table(name = "inquiry_upload_sessions")
class InquiryUploadSession(
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "user_id", nullable = false) val user: User,
    @Column(name = "object_key", nullable = false, unique = true, length = 512) val objectKey: String,
    @Column(name = "expected_content_type", nullable = false, length = 100) val expectedContentType: String,
    @Column(name = "expected_content_length", nullable = false) val expectedContentLength: Long,
    @Column(name = "expires_at", nullable = false) val expiresAt: LocalDateTime,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: InquiryUploadSessionStatus = InquiryUploadSessionStatus.ISSUED,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "upload_session_id") val id: Long? = null,
) : BaseTimeEntity() {
    fun verify() {
        status = InquiryUploadSessionStatus.VERIFIED
    }

    fun link() {
        status = InquiryUploadSessionStatus.LINKED
    }

    fun reject() {
        status = InquiryUploadSessionStatus.REJECTED
    }
}
