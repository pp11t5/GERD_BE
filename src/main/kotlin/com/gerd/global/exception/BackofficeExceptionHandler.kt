package com.gerd.global.exception

import com.gerd.global.apiPayload.GeneralException
import com.gerd.domain.food.controller.AdminFoodPageController
import com.gerd.domain.inquiry.controller.AdminInquiryPageController
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.servlet.mvc.support.RedirectAttributes
import jakarta.servlet.http.HttpServletRequest

@ControllerAdvice(assignableTypes = [AdminFoodPageController::class, AdminInquiryPageController::class])
class BackofficeExceptionHandler {
    @ExceptionHandler(GeneralException::class)
    fun handleGeneralException(
        e: GeneralException,
        request: HttpServletRequest,
        redirectAttributes: RedirectAttributes,
    ): String {
        redirectAttributes.addFlashAttribute("error", e.errorCode.message)
        val page = request.getParameter("page") ?: "0"
        val isUnknown = request.getParameter("isUnknown")
        val query = buildString {
            append("?page=")
            append(page)
            isUnknown?.let {
                append("&isUnknown=")
                append(it)
            }
        }
        return "redirect:/admin/backoffice/foods$query"
    }
}
