package com.gerd.domain.inquiry.dto

import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size

data class InquiryImagePresignRequestDTO(
    @field:NotEmpty @field:Size(max = 3, message = "사진은 최대 3장까지 업로드할 수 있습니다.") @field:Valid
    val images: List<InquiryImageUploadDTO>,
)

data class InquiryImageUploadDTO(
    @field:NotBlank val fileName: String,
    @field:NotBlank val contentType: String,
    @field:Positive @field:Max(10485760L)
    val contentLength: Long,
)

data class InquiryImagePresignResponseDTO(
    val uploads: List<InquiryImagePresignedDTO>,
)

data class InquiryImagePresignedDTO(
    val sessionId: Long,
    val key: String,
    val uploadUrl: String,
    val expiresInSeconds: Long,
)
