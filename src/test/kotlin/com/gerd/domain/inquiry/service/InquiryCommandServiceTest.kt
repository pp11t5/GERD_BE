package com.gerd.domain.inquiry.service

import com.gerd.domain.auth.entity.User
import com.gerd.domain.auth.exception.AuthErrorCode
import com.gerd.domain.auth.repository.UserRepository
import com.gerd.domain.inquiry.dto.BugInquiryRequestDTO
import com.gerd.domain.inquiry.dto.InquiryRequestDTO
import com.gerd.domain.inquiry.entity.Inquiry
import com.gerd.domain.inquiry.entity.InquiryType
import com.gerd.domain.inquiry.event.InquiryImageUploadEvent
import com.gerd.domain.inquiry.event.InquirySubmittedEvent
import com.gerd.domain.inquiry.repository.InquiryRepository
import com.gerd.global.apiPayload.GeneralException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.context.ApplicationEventPublisher
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class InquiryCommandServiceTest {
    @Mock
    private lateinit var inquiryRepository: InquiryRepository

    @Mock
    private lateinit var userRepository: UserRepository

    @Mock
    private lateinit var eventPublisher: ApplicationEventPublisher

    @Mock
    private lateinit var inquiryImageService: InquiryImageService

    private val service by lazy {
        InquiryCommandService(inquiryRepository, userRepository, eventPublisher, inquiryImageService)
    }

    private val userId = 1L
    private val user = User(id = userId, email = "a@test.com", nickname = "tester")

    private fun stubSave() {
        whenever(userRepository.findById(userId)).thenReturn(Optional.of(user))
        whenever(inquiryRepository.save(any<Inquiry>())).thenAnswer {
            val i = it.getArgument<Inquiry>(0)
            Inquiry(i.user, i.type, i.content, i.email, i.imageKeys, id = 5L)
        }
    }

    @Test
    fun `기능 제안은 FEATURE 타입으로 저장하고 앞뒤 공백을 제거한다`() {
        stubSave()

        val response = service.submitFeature(userId, InquiryRequestDTO("  기능 제안  ", " me@test.com "))

        assertThat(response.inquiryId).isEqualTo(5L)
        val saved =
            argumentCaptor<Inquiry>().run {
                verify(inquiryRepository).save(capture())
                firstValue
            }
        assertThat(saved.type).isEqualTo(InquiryType.FEATURE)
        assertThat(saved.content).isEqualTo("기능 제안")
        assertThat(saved.email).isEqualTo("me@test.com")
        verify(eventPublisher).publishEvent(InquirySubmittedEvent(5L, InquiryType.FEATURE, "기능 제안", "me@test.com", 0))
        verify(eventPublisher, never()).publishEvent(any<InquiryImageUploadEvent>())
    }

    @Test
    fun `기타 문의는 OTHER 타입으로 저장한다`() {
        stubSave()

        service.submitOther(userId, InquiryRequestDTO("기타"))

        val saved =
            argumentCaptor<Inquiry>().run {
                verify(inquiryRepository).save(capture())
                firstValue
            }
        assertThat(saved.type).isEqualTo(InquiryType.OTHER)
        assertThat(saved.email).isNull()
    }

    @Test
    fun `버그 제보는 검증된 사진 key를 저장하고 업로드 후처리 이벤트를 발행한다`() {
        stubSave()
        whenever(inquiryImageService.verifyAll(userId, listOf(1L, 2L))).thenReturn(listOf("k1", "k2"))

        service.submitBug(userId, BugInquiryRequestDTO("버그", null, listOf(1L, 2L)))

        val saved =
            argumentCaptor<Inquiry>().run {
                verify(inquiryRepository).save(capture())
                firstValue
            }
        assertThat(saved.type).isEqualTo(InquiryType.BUG)
        assertThat(saved.imageKeys).isEqualTo("k1\nk2")
        verify(eventPublisher).publishEvent(InquiryImageUploadEvent(5L, listOf("k1", "k2")))
        verify(eventPublisher).publishEvent(InquirySubmittedEvent(5L, InquiryType.BUG, "버그", null, 2))
    }

    @Test
    fun `사진 없는 버그 제보는 이벤트를 발행하지 않고 imageKeys가 null이다`() {
        stubSave()
        whenever(inquiryImageService.verifyAll(userId, emptyList())).thenReturn(emptyList())

        service.submitBug(userId, BugInquiryRequestDTO("버그"))

        val saved =
            argumentCaptor<Inquiry>().run {
                verify(inquiryRepository).save(capture())
                firstValue
            }
        assertThat(saved.imageKeys).isNull()
        verify(eventPublisher, never()).publishEvent(any<InquiryImageUploadEvent>())
        verify(eventPublisher).publishEvent(InquirySubmittedEvent(5L, InquiryType.BUG, "버그", null, 0))
    }

    @Test
    fun `유저가 없으면 USER_NOT_FOUND 예외이고 저장하지 않는다`() {
        whenever(userRepository.findById(userId)).thenReturn(Optional.empty())

        assertThatThrownBy { service.submitFeature(userId, InquiryRequestDTO("내용")) }
            .isInstanceOf(GeneralException::class.java)
            .extracting { (it as GeneralException).errorCode }
            .isEqualTo(AuthErrorCode.USER_NOT_FOUND)
        verify(inquiryRepository, never()).save(any<Inquiry>())
        verify(eventPublisher, never()).publishEvent(any<InquirySubmittedEvent>())
    }
}
