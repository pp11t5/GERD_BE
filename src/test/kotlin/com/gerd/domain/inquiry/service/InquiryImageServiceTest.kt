package com.gerd.domain.inquiry.service

import com.gerd.domain.auth.entity.User
import com.gerd.domain.auth.repository.UserRepository
import com.gerd.domain.inquiry.dto.InquiryImagePresignRequestDTO
import com.gerd.domain.inquiry.dto.InquiryImageUploadDTO
import com.gerd.domain.inquiry.entity.InquiryUploadSession
import com.gerd.domain.inquiry.entity.InquiryUploadSessionStatus
import com.gerd.domain.inquiry.exception.InquiryErrorCode
import com.gerd.domain.inquiry.repository.InquiryUploadSessionRepository
import com.gerd.global.apiPayload.GeneralException
import com.gerd.global.storage.UploadMetadata
import com.gerd.global.storage.UploadService
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class InquiryImageServiceTest {
    @Mock
    private lateinit var uploadService: UploadService

    @Mock
    private lateinit var sessionRepository: InquiryUploadSessionRepository

    @Mock
    private lateinit var userRepository: UserRepository

    @Mock
    private lateinit var sessionRejector: InquiryUploadSessionRejector

    private val service by lazy { InquiryImageService(uploadService, sessionRepository, userRepository, sessionRejector) }

    private val userId = 1L
    private val user = User(id = userId, email = "a@test.com", nickname = "tester")

    private fun image(
        contentType: String = "image/png",
        length: Long = 1_000L,
    ) = InquiryImageUploadDTO("shot.png", contentType, length)

    private fun session(
        owner: Long = userId,
        status: InquiryUploadSessionStatus = InquiryUploadSessionStatus.ISSUED,
        expiresAt: LocalDateTime = LocalDateTime.now().plusMinutes(5),
    ) = InquiryUploadSession(
        user = User(id = owner, email = "o@test.com", nickname = "owner"),
        objectKey = "inquiries/key.png",
        expectedContentType = "image/png",
        expectedContentLength = 1_000L,
        expiresAt = expiresAt,
        status = status,
        id = 10L,
    )

    private fun errorCodeOf(block: () -> Unit) =
        assertThatThrownBy { block() }
            .isInstanceOf(GeneralException::class.java)
            .extracting { (it as GeneralException).errorCode }

    @Nested
    inner class `presign 발급` {
        @Test
        fun `저장소가 설정되지 않으면 STORAGE_NOT_CONFIGURED 예외`() {
            whenever(uploadService.isConfigured()).thenReturn(false)

            errorCodeOf { service.presign(userId, InquiryImagePresignRequestDTO(listOf(image()))) }
                .isEqualTo(InquiryErrorCode.STORAGE_NOT_CONFIGURED)
        }

        @Test
        fun `전체 용량이 30MB를 넘으면 IMAGE_TOTAL_SIZE_EXCEEDED 예외`() {
            whenever(uploadService.isConfigured()).thenReturn(true)
            val tenMb = 10 * 1024 * 1024L
            val request = InquiryImagePresignRequestDTO(List(3) { image(length = tenMb) } + image(length = 1L))

            errorCodeOf { service.presign(userId, request) }
                .isEqualTo(InquiryErrorCode.IMAGE_TOTAL_SIZE_EXCEEDED)
        }

        @Test
        fun `허용되지 않은 content type이면 INVALID_IMAGE_CONTENT_TYPE 예외`() {
            whenever(uploadService.isConfigured()).thenReturn(true)

            errorCodeOf { service.presign(userId, InquiryImagePresignRequestDTO(listOf(image(contentType = "image/gif")))) }
                .isEqualTo(InquiryErrorCode.INVALID_IMAGE_CONTENT_TYPE)
            verify(sessionRepository, never()).save(any<InquiryUploadSession>())
        }

        @Test
        fun `정상 요청이면 이미지마다 업로드 세션과 URL을 발급한다`() {
            whenever(uploadService.isConfigured()).thenReturn(true)
            whenever(userRepository.findById(userId)).thenReturn(Optional.of(user))
            whenever(uploadService.presignPut(any(), any(), any(), any())).thenReturn("https://upload.test/put")
            whenever(sessionRepository.save(any<InquiryUploadSession>())).thenAnswer { invocation ->
                val s = invocation.getArgument<InquiryUploadSession>(0)
                InquiryUploadSession(s.user, s.objectKey, s.expectedContentType, s.expectedContentLength, s.expiresAt, id = 7L)
            }

            val response = service.presign(userId, InquiryImagePresignRequestDTO(listOf(image(), image("image/jpeg"))))

            assertThat(response.uploads).hasSize(2)
            assertThat(response.uploads.map { it.uploadUrl }).containsOnly("https://upload.test/put")
            assertThat(response.uploads.map { it.key }).allMatch { it.startsWith("inquiries/") }
            assertThat(response.uploads.map { it.key }.toSet()).hasSize(2)
        }

        @Test
        fun `파일명의 경로 구분자는 key에서 제거한다`() {
            whenever(uploadService.isConfigured()).thenReturn(true)
            whenever(userRepository.findById(userId)).thenReturn(Optional.of(user))
            whenever(uploadService.presignPut(any(), any(), any(), any())).thenReturn("https://upload.test/put")
            whenever(sessionRepository.save(any<InquiryUploadSession>()))
                .thenReturn(InquiryUploadSession(user, "k", "image/png", 1L, LocalDateTime.now(), id = 1L))

            service.presign(userId, InquiryImagePresignRequestDTO(listOf(InquiryImageUploadDTO("../../etc/passwd.png", "image/png", 10L))))

            val key =
                argumentCaptor<String>().run {
                    verify(uploadService).presignPut(capture(), any(), any(), any())
                    firstValue
                }
            assertThat(key).startsWith("inquiries/").endsWith("-passwd.png").doesNotContain("..")
        }
    }

    @Nested
    inner class `업로드 세션 검증` {
        @Test
        fun `세션이 없으면 UPLOAD_SESSION_NOT_FOUND 예외`() {
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.empty())

            errorCodeOf { service.verify(userId, 10L) }.isEqualTo(InquiryErrorCode.UPLOAD_SESSION_NOT_FOUND)
        }

        @Test
        fun `다른 유저의 세션이면 UPLOAD_SESSION_INVALID 예외이고 저장소를 조회하지 않는다`() {
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.of(session(owner = 99L)))

            errorCodeOf { service.verify(userId, 10L) }.isEqualTo(InquiryErrorCode.UPLOAD_SESSION_INVALID)
            verify(uploadService, never()).head(any())
            verify(sessionRejector, never()).reject(any())
        }

        @Test
        fun `만료된 세션이면 거절한다`() {
            val expired = session(expiresAt = LocalDateTime.now().minusMinutes(1))
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.of(expired))

            errorCodeOf { service.verify(userId, 10L) }.isEqualTo(InquiryErrorCode.UPLOAD_SESSION_INVALID)
            verify(sessionRejector).reject(10L)
        }

        @Test
        fun `업로드된 객체가 없으면 거절한다`() {
            val s = session()
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.of(s))
            whenever(uploadService.head(s.objectKey)).thenReturn(null)

            errorCodeOf { service.verify(userId, 10L) }.isEqualTo(InquiryErrorCode.UPLOAD_SESSION_INVALID)
            verify(sessionRejector).reject(10L)
        }

        @Test
        fun `용량이 발급 때와 다르면 객체를 삭제하고 거절한다`() {
            val s = session()
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.of(s))
            whenever(uploadService.head(s.objectKey)).thenReturn(UploadMetadata(2_000L, "image/png"))

            errorCodeOf { service.verify(userId, 10L) }.isEqualTo(InquiryErrorCode.UPLOAD_SESSION_INVALID)
            verify(sessionRejector).reject(10L)
            verify(uploadService).delete(s.objectKey)
        }

        @Test
        fun `정상 업로드면 VERIFIED로 바꾸고 key를 반환한다`() {
            val s = session()
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.of(s))
            whenever(uploadService.head(s.objectKey)).thenReturn(UploadMetadata(1_000L, "image/png"))

            assertThat(service.verify(userId, 10L)).isEqualTo(s.objectKey)
            assertThat(s.status).isEqualTo(InquiryUploadSessionStatus.VERIFIED)
        }
    }

    @Nested
    inner class `문의 첨부 검증` {
        @Test
        fun `업로드 완료 검증을 마친 세션도 첨부할 수 있고 LINKED가 된다`() {
            val s = session(status = InquiryUploadSessionStatus.VERIFIED)
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.of(s))
            whenever(uploadService.head(s.objectKey)).thenReturn(UploadMetadata(1_000L, "image/png"))

            assertThat(service.verifyAll(userId, listOf(10L))).containsExactly(s.objectKey)
            assertThat(s.status).isEqualTo(InquiryUploadSessionStatus.LINKED)
        }

        @Test
        fun `이미 다른 문의에 연결된 세션은 다시 첨부할 수 없다`() {
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.of(session(status = InquiryUploadSessionStatus.LINKED)))

            errorCodeOf { service.verifyAll(userId, listOf(10L)) }.isEqualTo(InquiryErrorCode.UPLOAD_SESSION_INVALID)
        }

        @Test
        fun `발급만 된 세션을 바로 첨부해도 검증 후 LINKED가 된다`() {
            val s = session()
            whenever(sessionRepository.findById(10L)).thenReturn(Optional.of(s))
            whenever(uploadService.head(s.objectKey)).thenReturn(UploadMetadata(1_000L, "image/png"))

            service.verifyAll(userId, listOf(10L))

            assertThat(s.status).isEqualTo(InquiryUploadSessionStatus.LINKED)
        }
    }

    @Test
    fun `isValid는 10MB 초과나 허용되지 않은 타입, 없는 객체면 false`() {
        whenever(uploadService.head("big")).thenReturn(UploadMetadata(InquiryImageService.MAX_IMAGE_BYTES + 1, "image/png"))
        whenever(uploadService.head("gif")).thenReturn(UploadMetadata(1L, "image/gif"))
        whenever(uploadService.head("none")).thenReturn(null)
        whenever(uploadService.head("ok")).thenReturn(UploadMetadata(1L, "image/webp"))

        assertThat(service.isValid("big")).isFalse()
        assertThat(service.isValid("gif")).isFalse()
        assertThat(service.isValid("none")).isFalse()
        assertThat(service.isValid("ok")).isTrue()
    }
}
