package com.gerd.domain.food.controller

import com.gerd.domain.food.dto.AdminUserFoodDTO
import com.gerd.domain.food.service.AdminFoodService
import com.gerd.domain.auth.security.AccessTokenBlacklist
import com.gerd.domain.auth.security.JwtProvider
import com.gerd.global.common.response.PageResponse
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.security.Principal

@WebMvcTest(controllers = [AdminFoodPageController::class])
@AutoConfigureMockMvc(addFilters = false)
class AdminFoodPageControllerTest @Autowired constructor(
    private val mockMvc: MockMvc,
) {
    @MockitoBean
    private lateinit var adminFoodService: AdminFoodService

    @MockitoBean
    private lateinit var jwtProvider: JwtProvider

    @MockitoBean
    private lateinit var accessTokenBlacklist: AccessTokenBlacklist

    @Test
    fun `로그인 화면을 반환한다`() {
        mockMvc.get("/admin/login").andExpect {
            status { isOk() }
            view { name("admin/login") }
        }
    }

    @Test
    fun `admin 경로는 음식 관리 화면으로 이동한다`() {
        mockMvc.get("/admin").andExpect {
            status { is3xxRedirection() }
            redirectedUrl("/admin/backoffice/foods")
        }
    }

    @Test
    fun `음식 목록 조회 조건을 서비스에 전달한다`() {
        whenever(adminFoodService.getAllUserFoods(any(), anyOrNull())).thenReturn(emptyPage())

        mockMvc.get("/admin/backoffice/foods") {
            param("page", "2")
            param("isUnknown", "true")
            with { request ->
                request.userPrincipal = Principal { "admin@test.com" }
                request
            }
        }.andExpect {
            status { isOk() }
            view { name("admin/foods") }
            model { attribute("isUnknown", true) }
        }

        verify(adminFoodService).getAllUserFoods(2, true)
    }

    @Test
    fun `음식 승격 성공 시 목록으로 이동한다`() {
        mockMvc.post("/admin/backoffice/foods/food-id/promote") {
            with(user("admin@test.com"))
            param("page", "1")
            param("isUnknown", "false")
        }.andExpect {
            status { is3xxRedirection() }
            redirectedUrl("/admin/backoffice/foods?page=1&isUnknown=false")
            flash { attribute("message", "음식을 승격했습니다.") }
        }
    }

    private fun emptyPage() = PageResponse<AdminUserFoodDTO>(
        content = emptyList(),
        page = 0,
        size = 100,
        totalElements = 0,
        totalPages = 0,
        hasNext = false,
        isFirst = true,
        isLast = true,
    )
}
