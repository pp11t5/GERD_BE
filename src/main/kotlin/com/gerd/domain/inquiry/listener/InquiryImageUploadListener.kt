package com.gerd.domain.inquiry.listener

import com.gerd.domain.inquiry.event.InquiryImageUploadEvent
import com.gerd.domain.inquiry.service.InquiryImageService
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

@Component
class InquiryImageUploadListener(
    private val imageService: InquiryImageService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Async("inquiryImageTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun onImageUpload(event: InquiryImageUploadEvent) {
        // presigned 업로드는 클라이언트가 완료하므로, 이 지점은 업로드 후처리/검증 확장 지점이다.
        if (!imageService.isConfigured()) {
            logger.warn("문의 사진 저장소가 설정되지 않아 검증을 건너뜁니다: inquiryId={}", event.inquiryId)
            return
        }
        event.imageKeys.filterNot(imageService::isValid).forEach(imageService::delete)
        logger.info("문의 사진 업로드 후처리 완료: inquiryId={}, imageCount={}", event.inquiryId, event.imageKeys.size)
    }
}
