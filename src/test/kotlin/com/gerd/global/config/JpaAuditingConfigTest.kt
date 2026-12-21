package com.gerd.global.config

import com.gerd.domain.auth.entity.User
import com.gerd.domain.inquiry.entity.Inquiry
import com.gerd.domain.inquiry.entity.InquiryType
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager
import org.springframework.context.annotation.Import
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.context.ActiveProfiles
import org.springframework.security.core.userdetails.User as SpringUser

@ActiveProfiles("test")
@DataJpaTest
@Import(QuerydslTestConfig::class, JpaAuditingConfig::class)
class JpaAuditingConfigTest
    @Autowired
    constructor(
        private val em: TestEntityManager,
    ) {
        @AfterEach
        fun clearAuthentication() {
            SecurityContextHolder.clearContext()
        }

        @Test
        fun `백오피스 관리자처럼 CustomUserDetails가 아닌 principal로 엔티티를 수정해도 커밋된다`() {
            val user = em.persist(User(email = "a@test.com", nickname = "tester"))
            val inquiry = em.persistAndFlush(Inquiry(user = user, type = InquiryType.BUG, content = "내용", email = null))
            val admin =
                SpringUser
                    .withUsername("admin")
                    .password("pw")
                    .roles("ADMIN")
                    .build()
            SecurityContextHolder.getContext().authentication =
                UsernamePasswordAuthenticationToken(admin, null, admin.authorities)

            inquiry.answered = true
            em.flush()
            em.clear()

            assertThat(em.find(Inquiry::class.java, requireNotNull(inquiry.id))?.answered).isTrue()
        }
    }
