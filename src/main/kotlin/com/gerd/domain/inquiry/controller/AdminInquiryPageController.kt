package com.gerd.domain.inquiry.controller

import com.gerd.domain.inquiry.dto.InquiryStatusUpdateDTO
import com.gerd.domain.inquiry.service.AdminInquiryService
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.servlet.mvc.support.RedirectAttributes
import java.security.Principal

@Controller
class AdminInquiryPageController(
    private val inquiryService: AdminInquiryService,
) {
    @GetMapping("/admin/backoffice/inquiries")
    fun inquiries(
        @RequestParam(defaultValue = "0") page: Int,
        principal: Principal,
        model: Model,
    ): String {
        model.addAttribute("inquiries", inquiryService.getPage(maxOf(page, 0)))
        model.addAttribute("adminName", principal.name)
        return "admin/inquiries"
    }

    @GetMapping("/admin/backoffice/inquiries/{inquiryId}")
    fun detail(
        @PathVariable inquiryId: Long,
        principal: Principal,
        model: Model,
    ): String {
        model.addAttribute("inquiry", inquiryService.getDetail(inquiryId))
        model.addAttribute("adminName", principal.name)
        return "admin/inquiry-detail"
    }

    @PostMapping("/admin/backoffice/inquiries/{inquiryId}/status")
    fun updateStatus(
        @PathVariable inquiryId: Long,
        @RequestParam(defaultValue = "false") answered: Boolean,
        @RequestParam(defaultValue = "false") resolved: Boolean,
        redirectAttributes: RedirectAttributes,
    ): String {
        inquiryService.updateStatus(inquiryId, InquiryStatusUpdateDTO(answered, resolved))
        redirectAttributes.addFlashAttribute("message", "문의 상태를 변경했습니다.")
        return "redirect:/admin/backoffice/inquiries/$inquiryId"
    }
}
