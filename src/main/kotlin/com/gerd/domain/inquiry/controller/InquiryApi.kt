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

    @Operation(
        summary = "오류신고 접수",
        description = """오류 내용, 선택 이메일, 사진 업로드 세션 ID(`imageSessionIds`, 최대 3개)를 접수합니다.

사진 첨부 흐름
1. `POST /api/v1/inquiries/images/presign`으로 업로드 URL과 `sessionId`를 받습니다.
2. 받은 `uploadUrl`로 사진을 PUT합니다.
3. (선택) `POST /api/v1/inquiries/images/{sessionId}/complete`로 업로드를 미리 검증합니다. 건너뛰어도 접수 시 서버가 다시 검증합니다.
4. 이 API에 `imageSessionIds`로 `sessionId`를 보냅니다. 이미 다른 문의에 연결된 세션이나 만료된 세션은 거절됩니다.""",
    )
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

    @Operation(
        summary = "문의 사진 업로드 URL 발급",
        description = """최대 3장, 사진 1장당 10MB, 전체 30MB까지 presigned 업로드 URL을 발급합니다. 허용 형식은 image/jpeg, image/png, image/webp이고, URL은 10분간 유효합니다.

업로드 주의사항
- `uploadUrl`로 PUT 요청을 보냅니다. 인증 헤더는 붙이지 않습니다.
- `Content-Type`과 `Content-Length`가 서명에 포함되어 있어서, 이 API 요청에 보낸 `contentType`, `contentLength`와 똑같은 값으로 PUT해야 합니다. 다르면 403이 납니다.
- 업로드 후 응답받은 `sessionId`를 오류신고 접수의 `imageSessionIds`에 보냅니다.""",
    )
    @ApiResponses(SwaggerResponse(responseCode = "200", description = "URL 발급 성공"))
    @PostMapping("/images/presign")
    fun presignImages(
        @CurrentUser user: CustomUserDetails,
        @RequestBody request: InquiryImagePresignRequestDTO,
    ): ResponseEntity<ApiResponse<InquiryImagePresignResponseDTO>>

    @Operation(
        summary = "문의 사진 업로드 완료",
        description = """R2 업로드 객체의 용량과 타입을 발급 때 값과 비교해 검증하고 세션을 VERIFIED 상태로 전환합니다.
호출은 선택이며, 오류신고 접수 시에도 검증합니다. 용량·타입 불일치 등 업로드 검증 실패 시 400(INQUIRY4004)이고 해당 세션은 다시 쓸 수 없습니다. 존재하지 않는 세션은 404(INQUIRY4041), 다른 사용자의 세션은 400(INQUIRY4004)으로 거절되지만 세션이 폐기되지는 않습니다.""",
    )
    @PostMapping("/images/{sessionId}/complete")
    fun completeImage(
        @CurrentUser user: CustomUserDetails,
        @PathVariable sessionId: Long,
    ): ResponseEntity<ApiResponse<String>>
}
