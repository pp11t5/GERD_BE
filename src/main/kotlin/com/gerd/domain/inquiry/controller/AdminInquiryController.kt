package com.gerd.domain.inquiry.controller

import com.gerd.domain.inquiry.dto.InquiryStatusUpdateDTO
import com.gerd.domain.inquiry.service.AdminInquiryService
import com.gerd.global.apiPayload.ApiResponse
import com.gerd.global.apiPayload.code.CommonSuccessCode
import com.gerd.global.common.response.PageResponse
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class AdminInquiryController(
    private val service: AdminInquiryService,
) : AdminInquiryApi {
    override fun getPage(page: Int) = ResponseEntity.ok(ApiResponse.onSuccess(service.getPage(page), CommonSuccessCode.OK))

    override fun getDetail(inquiryId: Long) = ResponseEntity.ok(ApiResponse.onSuccess(service.getDetail(inquiryId), CommonSuccessCode.OK))

    override fun updateStatus(
        inquiryId: Long,
        request: InquiryStatusUpdateDTO,
    ): ResponseEntity<ApiResponse<Unit>> {
        service.updateStatus(inquiryId, request)
        return ResponseEntity.ok(ApiResponse.onSuccess(Unit, CommonSuccessCode.OK))
    }
}
