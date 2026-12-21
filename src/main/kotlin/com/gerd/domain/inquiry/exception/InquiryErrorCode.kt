package com.gerd.domain.inquiry.exception

import com.gerd.global.apiPayload.code.BaseErrorCode
import org.springframework.http.HttpStatus

enum class InquiryErrorCode(
    override val httpStatus: HttpStatus,
    override val code: String,
    override val message: String,
) : BaseErrorCode {
    INVALID_IMAGE_KEY(HttpStatus.BAD_REQUEST, "INQUIRY4001", "유효하지 않은 사진 key입니다."),
    INVALID_IMAGE_CONTENT_TYPE(HttpStatus.BAD_REQUEST, "INQUIRY4002", "지원하지 않는 사진 형식입니다."),
    IMAGE_TOTAL_SIZE_EXCEEDED(HttpStatus.BAD_REQUEST, "INQUIRY4003", "사진 전체 용량은 30MB를 초과할 수 없습니다."),
    STORAGE_NOT_CONFIGURED(HttpStatus.INTERNAL_SERVER_ERROR, "INQUIRY5001", "사진 저장소가 설정되지 않았습니다."),
    INQUIRY_NOT_FOUND(HttpStatus.NOT_FOUND, "INQUIRY4042", "문의를 찾을 수 없습니다."),
    UPLOAD_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "INQUIRY4041", "업로드 세션을 찾을 수 없습니다."),
    UPLOAD_SESSION_INVALID(HttpStatus.BAD_REQUEST, "INQUIRY4004", "유효하지 않은 업로드 세션입니다."),
}
