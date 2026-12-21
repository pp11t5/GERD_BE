package com.gerd.domain.inquiry.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import java.util.concurrent.Executor

@Configuration
class InquiryTaskExecutorConfig {
    @Bean(name = ["inquiryImageTaskExecutor"])
    fun inquiryImageTaskExecutor(): Executor =
        ThreadPoolTaskExecutor().apply {
            corePoolSize = 2
            maxPoolSize = 5
            queueCapacity = 100
            setThreadNamePrefix("inquiry-image-async-")
            initialize()
        }
}
