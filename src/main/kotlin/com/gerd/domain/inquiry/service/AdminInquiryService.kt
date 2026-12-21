package com.gerd.domain.inquiry.service

import com.gerd.domain.inquiry.dto.AdminInquiryDetailDTO
import com.gerd.domain.inquiry.dto.AdminInquirySummaryDTO
import com.gerd.domain.inquiry.dto.InquiryStatusUpdateDTO
import com.gerd.domain.inquiry.dto.toAdminSummary
import com.gerd.domain.inquiry.exception.InquiryErrorCode
import com.gerd.domain.inquiry.repository.InquiryRepository
import com.gerd.global.apiPayload.GeneralException
import com.gerd.global.common.response.PageResponse
import com.gerd.global.storage.UploadService
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class AdminInquiryService(
    private val inquiryRepository: InquiryRepository,
    private val uploadService: UploadService,
) {
    @Transactional(readOnly = true)
    fun getPage(page: Int): PageResponse<AdminInquirySummaryDTO> =
        PageResponse.of(inquiryRepository.findAllByOrderByIdDesc(PageRequest.of(page, 20))) { it.toAdminSummary() }

    @Transactional(readOnly = true)
    fun getDetail(id: Long): AdminInquiryDetailDTO {
        val inquiry = inquiryRepository.findById(id).orElseThrow { GeneralException(InquiryErrorCode.INQUIRY_NOT_FOUND) }
        val imageUrls =
            inquiry.imageKeys
                ?.lines()
                ?.filter {
                    it.isNotBlank()
                }?.map { uploadService.presignGet(it, java.time.Duration.ofMinutes(5)) }
                .orEmpty()
        return AdminInquiryDetailDTO(
            requireNotNull(inquiry.id),
            requireNotNull(inquiry.user.id),
            inquiry.type,
            inquiry.content,
            inquiry.email,
            imageUrls,
            inquiry.answered,
            inquiry.resolved,
            inquiry.createdAt?.toString(),
        )
    }

    @Transactional
    fun updateStatus(
        id: Long,
        request: InquiryStatusUpdateDTO,
    ) {
        val inquiry = inquiryRepository.findById(id).orElseThrow { GeneralException(InquiryErrorCode.INQUIRY_NOT_FOUND) }
        inquiry.answered = request.answered
        inquiry.resolved = request.resolved
    }
}
