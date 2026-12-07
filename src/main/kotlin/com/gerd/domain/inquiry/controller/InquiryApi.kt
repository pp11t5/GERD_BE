package com.gerd.domain.inquiry.controller

import com.gerd.domain.auth.security.CustomUserDetails
import com.gerd.domain.inquiry.dto.BugInquiryRequestDTO
import com.gerd.domain.inquiry.dto.InquiryImagePresignRequestDTO
import com.gerd.domain.inquiry.dto.InquiryImagePresignResponseDTO
import com.gerd.domain.inquiry.dto.InquiryRequestDTO
import com.gerd.domain.inquiry.dto.InquiryResponseDTO
import com.gerd.global.annotation.CurrentUser
import com.gerd.global.apiPayload.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerResponse

@Tag(name = "Inquiry", description = "문의 API")
@RequestMapping("/api/v1/inquiries")
interface InquiryApi {
    @Operation(summary = "기능제안 접수", description = "기능제안 내용과 선택 이메일을 접수합니다.")
    @ApiResponses(SwaggerResponse(responseCode = "201", description = "접수 성공"))
    @PostMapping("/feature")
    fun submitFeature(
        @CurrentUser user: CustomUserDetails,
        @RequestBody request: InquiryRequestDTO,
    ): ResponseEntity<ApiResponse<InquiryResponseDTO>>

    @Operation(summary = "오류신고 접수", description = "오류 내용, 선택 이메일, presigned 업로드가 완료된 사진 key를 최대 3개까지 접수합니다.")
    @ApiResponses(SwaggerResponse(responseCode = "201", description = "접수 성공"))
    @PostMapping("/bug")
    fun submitBug(
        @CurrentUser user: CustomUserDetails,
        @RequestBody request: BugInquiryRequestDTO,
    ): ResponseEntity<ApiResponse<InquiryResponseDTO>>

    @Operation(summary = "기타 문의 접수", description = "기타 문의 내용과 선택 이메일을 접수합니다.")
    @ApiResponses(SwaggerResponse(responseCode = "201", description = "접수 성공"))
    @PostMapping("/other")
    fun submitOther(
        @CurrentUser user: CustomUserDetails,
        @RequestBody request: InquiryRequestDTO,
    ): ResponseEntity<ApiResponse<InquiryResponseDTO>>

    @Operation(summary = "문의 사진 업로드 URL 발급", description = "최대 3장, 사진 1장당 10MB, 전체 30MB까지 presigned 업로드 URL을 발급합니다.")
    @ApiResponses(SwaggerResponse(responseCode = "200", description = "URL 발급 성공"))
    @PostMapping("/images/presign")
    fun presignImages(
        @CurrentUser user: CustomUserDetails,
        @RequestBody request: InquiryImagePresignRequestDTO,
    ): ResponseEntity<ApiResponse<InquiryImagePresignResponseDTO>>

    @Operation(summary = "문의 사진 업로드 완료", description = "R2 업로드 객체를 검증하고 업로드 세션을 VERIFIED 상태로 전환합니다.")
    @PostMapping("/images/{sessionId}/complete")
    fun completeImage(
        @CurrentUser user: CustomUserDetails,
        @PathVariable sessionId: Long,
    ): ResponseEntity<ApiResponse<String>>
}
