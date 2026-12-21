package com.gerd.domain.inquiry.service

import com.gerd.domain.inquiry.repository.InquiryUploadSessionRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

@Component
class InquiryUploadSessionRejector(
    private val sessionRepository: InquiryUploadSessionRepository,
) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun reject(sessionId: Long) {
        sessionRepository.findById(sessionId).ifPresent { it.reject() }
    }
}
