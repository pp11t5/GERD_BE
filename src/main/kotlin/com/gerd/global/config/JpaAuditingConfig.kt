package com.gerd.global.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.auditing.DateTimeProvider
import org.springframework.data.jpa.repository.config.EnableJpaAuditing
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Optional

@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "koreaDateTimeProvider")
class JpaAuditingConfig {
    // JVM timezone 설정과 무관하게 항상 KST로 감사 시각 고정
    @Bean
    fun koreaDateTimeProvider() =
        DateTimeProvider {
            Optional.of(LocalDateTime.now(ZoneId.of("Asia/Seoul")))
        }
}
