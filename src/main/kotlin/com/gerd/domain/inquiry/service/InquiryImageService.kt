package com.gerd.domain.inquiry.service

import com.gerd.domain.inquiry.dto.InquiryImagePresignRequestDTO
import com.gerd.domain.inquiry.dto.InquiryImagePresignResponseDTO
import com.gerd.domain.inquiry.dto.InquiryImagePresignedDTO
import com.gerd.domain.inquiry.entity.InquiryUploadSession
import com.gerd.domain.inquiry.entity.InquiryUploadSessionStatus
import com.gerd.domain.inquiry.repository.InquiryUploadSessionRepository
import com.gerd.domain.auth.repository.UserRepository
import com.gerd.domain.inquiry.exception.InquiryErrorCode
import com.gerd.global.storage.UploadService
import com.gerd.global.apiPayload.GeneralException
import org.springframework.stereotype.Service
import java.time.Duration
import java.util.UUID
import java.time.LocalDateTime
import org.springframework.transaction.annotation.Transactional

@Service
class InquiryImageService(
    private val uploadService: UploadService,
    private val sessionRepository: InquiryUploadSessionRepository,
    private val userRepository: UserRepository,
) {
    fun isConfigured(): Boolean = uploadService.isConfigured()

    fun presign(userId: Long, request: InquiryImagePresignRequestDTO): InquiryImagePresignResponseDTO {
        if (!uploadService.isConfigured()) throw GeneralException(InquiryErrorCode.STORAGE_NOT_CONFIGURED)
        if (request.images.sumOf { it.contentLength } > MAX_TOTAL_BYTES) throw GeneralException(InquiryErrorCode.IMAGE_TOTAL_SIZE_EXCEEDED)
        val uploads = request.images.map { image ->
            if (image.contentType !in ALLOWED_CONTENT_TYPES) throw GeneralException(InquiryErrorCode.INVALID_IMAGE_CONTENT_TYPE)
            val key = "inquiries/${UUID.randomUUID()}-${image.fileName.substringAfterLast('/')}"
            val uploadUrl = uploadService.presignPut(key, image.contentType, image.contentLength, PRESIGN_DURATION)
            val user = userRepository.findById(userId).orElseThrow { GeneralException(com.gerd.domain.auth.exception.AuthErrorCode.USER_NOT_FOUND) }
            val session = sessionRepository.save(InquiryUploadSession(user, key, image.contentType, image.contentLength, LocalDateTime.now().plus(PRESIGN_DURATION)))
            InquiryImagePresignedDTO(session.id ?: error("업로드 세션 ID가 없습니다."), key, uploadUrl, PRESIGN_DURATION.seconds)
        }
        return InquiryImagePresignResponseDTO(uploads)
    }

    @Transactional
    fun verify(userId: Long, sessionId: Long): String = verifySession(userId, sessionId).objectKey

    @Transactional
    fun verifyAll(userId: Long, sessionIds: List<Long>): List<String> =
        sessionIds.map { sessionId -> verifySession(userId, sessionId).also { it.link() }.objectKey }

    private fun verifySession(userId: Long, sessionId: Long): InquiryUploadSession {
        val session = sessionRepository.findById(sessionId).orElseThrow { GeneralException(InquiryErrorCode.UPLOAD_SESSION_NOT_FOUND) }
        if (session.user.id != userId || session.status !in ATTACHABLE_STATUSES || session.expiresAt.isBefore(LocalDateTime.now())) {
            session.reject()
            throw GeneralException(InquiryErrorCode.UPLOAD_SESSION_INVALID)
        }
        val metadata = uploadService.head(session.objectKey)
        if (metadata == null || metadata.contentLength != session.expectedContentLength || metadata.contentType != session.expectedContentType || !isValid(session.objectKey)) {
            session.reject()
            uploadService.delete(session.objectKey)
            throw GeneralException(InquiryErrorCode.UPLOAD_SESSION_INVALID)
        }
        session.verify()
        return session
    }

    fun isValid(key: String): Boolean {
        val metadata = uploadService.head(key) ?: return false
        return metadata.contentLength <= MAX_IMAGE_BYTES && metadata.contentType in ALLOWED_CONTENT_TYPES
    }

    fun delete(key: String) {
        uploadService.delete(key)
    }

    companion object {
        const val MAX_IMAGE_BYTES = 10 * 1024 * 1024L
        const val MAX_TOTAL_BYTES = 30 * 1024 * 1024L
        val ALLOWED_CONTENT_TYPES = setOf("image/jpeg", "image/png", "image/webp")
        private val ATTACHABLE_STATUSES = setOf(InquiryUploadSessionStatus.ISSUED, InquiryUploadSessionStatus.VERIFIED)
        val PRESIGN_DURATION: Duration = Duration.ofMinutes(10)
    }
}
