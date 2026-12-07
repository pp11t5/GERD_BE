package com.gerd.domain.inquiry.event

import com.gerd.domain.inquiry.entity.InquiryType

data class InquirySubmittedEvent(
    val inquiryId: Long,
    val type: InquiryType,
    val content: String,
    val email: String?,
    val imageCount: Int,
)
