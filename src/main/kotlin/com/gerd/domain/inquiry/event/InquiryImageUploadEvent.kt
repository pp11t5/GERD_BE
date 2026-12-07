package com.gerd.domain.inquiry.event

/**
 * 문의 저장 커밋 후 사진 후처리를 비동기로 실행하기 위한 이벤트.
 * 사진 바이너리는 presigned URL로 이미 오브젝트 스토리지에 업로드되고, 이벤트에는 key만 전달한다.
 */
data class InquiryImageUploadEvent(
    val inquiryId: Long,
    val imageKeys: List<String>,
)
