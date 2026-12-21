package com.gerd.domain.inquiry.service

import com.gerd.domain.auth.exception.AuthErrorCode
import com.gerd.domain.auth.repository.UserRepository
import com.gerd.domain.inquiry.dto.InquiryImagePresignRequestDTO
import com.gerd.domain.inquiry.dto.InquiryImagePresignResponseDTO
import com.gerd.domain.inquiry.dto.InquiryImagePresignedDTO
import com.gerd.domain.inquiry.entity.InquiryUploadSession
import com.gerd.domain.inquiry.entity.InquiryUploadSessionStatus
import com.gerd.domain.inquiry.exception.InquiryErrorCode
import com.gerd.domain.inquiry.repository.InquiryUploadSessionRepository
import com.gerd.global.apiPayload.GeneralException
import com.gerd.global.storage.UploadService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.LocalDateTime
import java.util.UUID

@Service
class InquiryImageService(
    private val uploadService: UploadService,
    private val sessionRepository: InquiryUploadSessionRepository,
    private val userRepository: UserRepository,
    private val sessionRejector: InquiryUploadSessionRejector,
) {
    fun isConfigured(): Boolean = uploadService.isConfigured()

    fun presign(
        userId: Long,
        request: InquiryImagePresignRequestDTO,
    ): InquiryImagePresignResponseDTO {
        if (!uploadService.isConfigured()) {
            throw GeneralException(InquiryErrorCode.STORAGE_NOT_CONFIGURED)
        }
        if (request.images.sumOf { it.contentLength } > MAX_TOTAL_BYTES) {
            throw GeneralException(InquiryErrorCode.IMAGE_TOTAL_SIZE_EXCEEDED)
        }
        if (request.images.any { it.contentType !in ALLOWED_CONTENT_TYPES }) {
            throw GeneralException(InquiryErrorCode.INVALID_IMAGE_CONTENT_TYPE)
        }
        val user =
            userRepository
                .findById(userId)
                .orElseThrow { GeneralException(AuthErrorCode.USER_NOT_FOUND) }
        val uploads =
            request.images.map { image ->
                val key = "inquiries/${UUID.randomUUID()}-${image.fileName.substringAfterLast('/')}"
                val uploadUrl = uploadService.presignPut(key, image.contentType, image.contentLength, PRESIGN_DURATION)
                val session =
                    sessionRepository.save(
                        InquiryUploadSession(
                            user,
                            key,
                            image.contentType,
                            image.contentLength,
                            LocalDateTime.now().plus(PRESIGN_DURATION),
                        ),
                    )
                InquiryImagePresignedDTO(
                    session.id ?: error("업로드 세션 ID가 없습니다."),
                    key,
                    uploadUrl,
                    PRESIGN_DURATION.seconds,
                )
            }
        return InquiryImagePresignResponseDTO(uploads)
    }

    @Transactional
    fun verify(
        userId: Long,
        sessionId: Long,
    ): String = verifySession(userId, sessionId).objectKey

    @Transactional
    fun verifyAll(
        userId: Long,
        sessionIds: List<Long>,
    ): List<String> =
        sessionIds.map { sessionId ->
            verifySession(userId, sessionId).also { it.link() }.objectKey
        }

    private fun verifySession(
        userId: Long,
        sessionId: Long,
    ): InquiryUploadSession {
        val session =
            sessionRepository
                .findById(sessionId)
                .orElseThrow { GeneralException(InquiryErrorCode.UPLOAD_SESSION_NOT_FOUND) }
        if (session.user.id != userId) {
            throw GeneralException(InquiryErrorCode.UPLOAD_SESSION_INVALID)
        }
        if (!isAttachable(session)) {
            rejectAndFail(sessionId)
        }
        val metadata = uploadService.head(session.objectKey)
        val matchesIssued =
            metadata != null &&
                metadata.contentLength == session.expectedContentLength &&
                metadata.contentType == session.expectedContentType
        if (!matchesIssued) {
            uploadService.delete(session.objectKey)
            rejectAndFail(sessionId)
        }
        session.verify()
        return session
    }

    private fun isAttachable(session: InquiryUploadSession): Boolean =
        session.status in ATTACHABLE_STATUSES && !session.expiresAt.isBefore(LocalDateTime.now())

    // 호출 트랜잭션이 예외로 롤백되어도 거절 상태는 남아야 해서 별도 트랜잭션으로 기록
    private fun rejectAndFail(sessionId: Long): Nothing {
        sessionRejector.reject(sessionId)
        throw GeneralException(InquiryErrorCode.UPLOAD_SESSION_INVALID)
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
        val PRESIGN_DURATION: Duration = Duration.ofMinutes(10)
        private val ATTACHABLE_STATUSES =
            setOf(
                InquiryUploadSessionStatus.ISSUED,
                InquiryUploadSessionStatus.VERIFIED,
            )
    }
}
