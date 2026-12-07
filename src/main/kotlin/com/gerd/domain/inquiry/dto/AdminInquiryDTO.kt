package com.gerd.domain.inquiry.dto

import com.gerd.domain.inquiry.entity.Inquiry
import com.gerd.domain.inquiry.entity.InquiryType

data class AdminInquirySummaryDTO(
    val inquiryId: Long,
    val type: InquiryType,
    val email: String?,
    val answered: Boolean,
    val resolved: Boolean,
    val createdAt: String?,
)

data class AdminInquiryDetailDTO(
    val inquiryId: Long,
    val userId: Long,
    val type: InquiryType,
    val content: String,
    val email: String?,
    val imageUrls: List<String>,
    val answered: Boolean,
    val resolved: Boolean,
    val createdAt: String?,
)

data class InquiryStatusUpdateDTO(
    val answered: Boolean,
    val resolved: Boolean,
)

fun Inquiry.toAdminSummary() = AdminInquirySummaryDTO(requireNotNull(id), type, email, answered, resolved, createdAt?.toString())
