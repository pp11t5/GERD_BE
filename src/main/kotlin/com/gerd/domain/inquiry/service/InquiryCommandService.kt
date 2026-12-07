package com.gerd.domain.inquiry.service

import com.gerd.domain.auth.exception.AuthErrorCode
import com.gerd.domain.auth.repository.UserRepository
import com.gerd.domain.inquiry.dto.BugInquiryRequestDTO
import com.gerd.domain.inquiry.dto.InquiryRequestDTO
import com.gerd.domain.inquiry.dto.InquiryResponseDTO
import com.gerd.domain.inquiry.entity.Inquiry
import com.gerd.domain.inquiry.entity.InquiryType
import com.gerd.domain.inquiry.event.InquiryImageUploadEvent
import com.gerd.domain.inquiry.event.InquirySubmittedEvent
import com.gerd.domain.inquiry.exception.InquiryErrorCode
import com.gerd.domain.inquiry.repository.InquiryRepository
import com.gerd.global.apiPayload.GeneralException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class InquiryCommandService(
    private val inquiryRepository: InquiryRepository,
    private val userRepository: UserRepository,
    private val eventPublisher: ApplicationEventPublisher,
    private val inquiryImageService: InquiryImageService,
) {
    @Transactional
    fun submitFeature(
        userId: Long,
        request: InquiryRequestDTO,
    ) = submit(userId, InquiryType.FEATURE, request.content, request.email)

    @Transactional
    fun submitOther(
        userId: Long,
        request: InquiryRequestDTO,
    ) = submit(userId, InquiryType.OTHER, request.content, request.email)

    @Transactional
    fun submitBug(
        userId: Long,
        request: BugInquiryRequestDTO,
    ): InquiryResponseDTO =
        submit(userId, InquiryType.BUG, request.content, request.email, inquiryImageService.verifyAll(userId, request.imageSessionIds))

    private fun submit(
        userId: Long,
        type: InquiryType,
        content: String,
        email: String?,
        imageKeys: List<String> = emptyList(),
    ): InquiryResponseDTO {
        val user = userRepository.findById(userId).orElseThrow { GeneralException(AuthErrorCode.USER_NOT_FOUND) }
        val inquiry =
            inquiryRepository
                .save(
                    Inquiry(
                        user = user,
                        type = type,
                        content = content.trim(),
                        email = email?.trim(),
                        imageKeys =
                            imageKeys
                                .takeIf {
                                    it.isNotEmpty()
                                }?.joinToString("\n"),
                    ),
                )
        val inquiryId = inquiry.id ?: error("저장된 문의 ID가 없습니다.")
        if (imageKeys.isNotEmpty()) eventPublisher.publishEvent(InquiryImageUploadEvent(inquiryId, imageKeys))
        eventPublisher.publishEvent(InquirySubmittedEvent(inquiryId, type, inquiry.content, inquiry.email, imageKeys.size))
        return InquiryResponseDTO(inquiryId)
    }
}
