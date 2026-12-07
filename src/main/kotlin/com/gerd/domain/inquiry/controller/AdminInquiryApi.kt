package com.gerd.domain.inquiry.controller

import com.gerd.domain.inquiry.dto.*
import com.gerd.global.apiPayload.ApiResponse
import com.gerd.global.common.response.PageResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import org.springframework.http.ResponseEntity
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.*

@Validated
@Tag(name = "관리자 문의 관리", description = "문의 조회 및 처리 상태 관리 API")
@RequestMapping("/api/v1/admin/inquiries")
interface AdminInquiryApi {
    @Operation(summary = "문의 목록 조회")
    @ApiResponses(SwaggerResponse(responseCode = "200", description = "조회 성공"))
    @GetMapping fun getPage(@Min(0) @RequestParam(defaultValue = "0") page: Int): ResponseEntity<ApiResponse<PageResponse<AdminInquirySummaryDTO>>>
    @Operation(summary = "문의 상세 조회")
    @GetMapping("/{inquiryId}") fun getDetail(@PathVariable inquiryId: Long): ResponseEntity<ApiResponse<AdminInquiryDetailDTO>>
    @Operation(summary = "문의 답변·해결 상태 변경")
    @PatchMapping("/{inquiryId}/status") fun updateStatus(@PathVariable inquiryId: Long, @Valid @RequestBody request: InquiryStatusUpdateDTO): ResponseEntity<ApiResponse<Unit>>
}
