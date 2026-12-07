package com.gerd.domain.inquiry.service

import com.gerd.domain.auth.entity.User
import com.gerd.domain.inquiry.dto.InquiryStatusUpdateDTO
import com.gerd.domain.inquiry.entity.Inquiry
import com.gerd.domain.inquiry.entity.InquiryType
import com.gerd.domain.inquiry.exception.InquiryErrorCode
import com.gerd.domain.inquiry.repository.InquiryRepository
import com.gerd.global.apiPayload.GeneralException
import com.gerd.global.storage.UploadService
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class AdminInquiryServiceTest {

    @Mock
    private lateinit var inquiryRepository: InquiryRepository

    @Mock
    private lateinit var uploadService: UploadService

    private val service by lazy { AdminInquiryService(inquiryRepository, uploadService) }

    private val user = User(id = 1L, email = "a@test.com", nickname = "tester")

    private fun inquiry(imageKeys: String? = null) =
        Inquiry(user = user, type = InquiryType.BUG, content = "내용", email = null, imageKeys = imageKeys, id = 3L)

    @Test
    fun `상세 조회는 저장된 사진 key마다 조회용 URL을 만든다`() {
        whenever(inquiryRepository.findById(3L)).thenReturn(Optional.of(inquiry("k1\nk2\n")))
        whenever(uploadService.presignGet(any(), any())).thenAnswer { "https://get.test/${it.getArgument<String>(0)}" }

        val detail = service.getDetail(3L)

        assertThat(detail.imageUrls).containsExactly("https://get.test/k1", "https://get.test/k2")
        assertThat(detail.userId).isEqualTo(1L)
    }

    @Test
    fun `사진이 없으면 imageUrls는 빈 목록이다`() {
        whenever(inquiryRepository.findById(3L)).thenReturn(Optional.of(inquiry()))

        assertThat(service.getDetail(3L).imageUrls).isEmpty()
    }

    @Test
    fun `없는 문의를 조회하면 INQUIRY_NOT_FOUND 예외`() {
        whenever(inquiryRepository.findById(9L)).thenReturn(Optional.empty())

        assertThatThrownBy { service.getDetail(9L) }
            .isInstanceOf(GeneralException::class.java)
            .extracting { (it as GeneralException).errorCode }
            .isEqualTo(InquiryErrorCode.INQUIRY_NOT_FOUND)
    }

    @Test
    fun `상태 변경은 answered와 resolved를 갱신한다`() {
        val target = inquiry()
        whenever(inquiryRepository.findById(3L)).thenReturn(Optional.of(target))

        service.updateStatus(3L, InquiryStatusUpdateDTO(answered = true, resolved = true))

        assertThat(target.answered).isTrue()
        assertThat(target.resolved).isTrue()
    }

    @Test
    fun `없는 문의의 상태를 변경하면 INQUIRY_NOT_FOUND 예외`() {
        whenever(inquiryRepository.findById(9L)).thenReturn(Optional.empty())

        assertThatThrownBy { service.updateStatus(9L, InquiryStatusUpdateDTO(true, false)) }
            .isInstanceOf(GeneralException::class.java)
            .extracting { (it as GeneralException).errorCode }
            .isEqualTo(InquiryErrorCode.INQUIRY_NOT_FOUND)
    }
}
