package com.gerd.domain.inquiry.controller

import com.gerd.domain.auth.security.CustomUserDetails
import com.gerd.domain.inquiry.dto.BugInquiryRequestDTO
import com.gerd.domain.inquiry.dto.InquiryImagePresignRequestDTO
import com.gerd.domain.inquiry.dto.InquiryImagePresignResponseDTO
import com.gerd.domain.inquiry.dto.InquiryRequestDTO
import com.gerd.domain.inquiry.dto.InquiryResponseDTO
import com.gerd.domain.inquiry.service.InquiryCommandService
import com.gerd.domain.inquiry.service.InquiryImageService
import com.gerd.global.apiPayload.ApiResponse
import com.gerd.global.apiPayload.code.CommonSuccessCode
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class InquiryController(
    private val inquiryCommandService: InquiryCommandService,
    private val inquiryImageService: InquiryImageService,
) : InquiryApi {
    override fun submitFeature(
        user: CustomUserDetails,
        @Valid request: InquiryRequestDTO,
    ) = created(inquiryCommandService.submitFeature(user.userId, request))

    override fun submitBug(
        user: CustomUserDetails,
        @Valid request: BugInquiryRequestDTO,
    ) = created(inquiryCommandService.submitBug(user.userId, request))

    override fun submitOther(
        user: CustomUserDetails,
        @Valid request: InquiryRequestDTO,
    ) = created(inquiryCommandService.submitOther(user.userId, request))

    override fun presignImages(
        user: CustomUserDetails,
        @Valid request: InquiryImagePresignRequestDTO,
    ): ResponseEntity<ApiResponse<InquiryImagePresignResponseDTO>> =
        ResponseEntity
            .status(
                CommonSuccessCode.OK.httpStatus,
            ).body(ApiResponse.onSuccess(inquiryImageService.presign(user.userId, request), CommonSuccessCode.OK))

    override fun completeImage(
        user: CustomUserDetails,
        sessionId: Long,
    ): ResponseEntity<ApiResponse<String>> =
        ResponseEntity
            .status(
                CommonSuccessCode.OK.httpStatus,
            ).body(ApiResponse.onSuccess(inquiryImageService.verify(user.userId, sessionId), CommonSuccessCode.OK))

    private fun created(result: InquiryResponseDTO): ResponseEntity<ApiResponse<InquiryResponseDTO>> =
        ResponseEntity.status(CommonSuccessCode.CREATED.httpStatus).body(ApiResponse.onSuccess(result, CommonSuccessCode.CREATED))
}
