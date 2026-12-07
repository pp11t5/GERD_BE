package com.gerd.domain.inquiry.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class InquiryRequestDTO(
    @field:NotBlank(message = "의견 내용은 필수입니다.")
    @field:Size(max = 5000, message = "의견 내용은 5000자 이하여야 합니다.")
    val content: String,

    @field:Email(message = "이메일 형식이 올바르지 않습니다.")
    @field:Size(max = 254, message = "이메일은 254자 이하여야 합니다.")
    val email: String? = null,
)

data class BugInquiryRequestDTO(
    @field:NotBlank(message = "의견 내용은 필수입니다.")
    @field:Size(max = 5000, message = "의견 내용은 5000자 이하여야 합니다.")
    val content: String,

    @field:Email(message = "이메일 형식이 올바르지 않습니다.")
    @field:Size(max = 254, message = "이메일은 254자 이하여야 합니다.")
    val email: String? = null,

    @field:Size(max = 3, message = "사진은 최대 3장까지 첨부할 수 있습니다.")
    val imageSessionIds: List<Long> = emptyList(),
)
