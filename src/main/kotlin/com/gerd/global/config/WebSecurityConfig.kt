package com.gerd.global.config

import com.gerd.domain.auth.filter.JwtAuthenticationFilter
import com.gerd.domain.auth.filter.JwtExceptionFilter
import com.gerd.domain.auth.security.CustomAccessDeniedHandler
import com.gerd.domain.auth.security.CustomAuthenticationEntryPoint
import com.gerd.global.filter.SensitivePathBlockFilter
import com.gerd.global.config.properties.RateLimitProperties
import com.gerd.global.config.properties.AdminProperties
import com.gerd.global.config.properties.SwaggerProperties
import com.gerd.global.ratelimit.ClientIpResolver
import com.gerd.global.ratelimit.RateLimitBuckets
import com.gerd.global.ratelimit.RateLimitFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.authentication.dao.DaoAuthenticationProvider
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.provisioning.InMemoryUserDetailsManager
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
class WebSecurityConfig(
    private val jwtExceptionFilter: JwtExceptionFilter,
    private val jwtAuthenticationFilter: JwtAuthenticationFilter,
    private val customAccessDeniedHandler: CustomAccessDeniedHandler,
    private val customAuthenticationEntryPoint: CustomAuthenticationEntryPoint,
    private val swaggerProperties: SwaggerProperties,
    private val rateLimitProperties: RateLimitProperties,
    private val rateLimitBuckets: RateLimitBuckets,
    private val clientIpResolver: ClientIpResolver,
    private val adminProperties: AdminProperties,
) {
    companion object {
        val SWAGGER_URLS = arrayOf(
            "/swagger-ui/**",
            "/v3/api-docs/**",
        )
        val PUBLIC_URLS = arrayOf(
            "/actuator/health",
            "/health/**",
            "/api/v1/auth/dev-login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/*/login",
            "/api/v1/auth/*/recover",
            "/api/v1/consent/terms",
            "/api/v1/auth/admin/login",
            "/api/v1/webhooks/sentry",
            "/admin/login.html",
            "/admin/index.html",
        )
    }

    @Bean
    @Order(0)
    fun backofficeSecurityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .securityMatcher("/admin/**")
            .authenticationProvider(backofficeAuthenticationProvider())
            .authorizeHttpRequests { auth ->
                auth.requestMatchers("/admin/login").permitAll()
                auth.anyRequest().hasRole("ADMIN")
            }
            .formLogin { form ->
                form.loginPage("/admin/login")
                    .loginProcessingUrl("/admin/login")
                    .defaultSuccessUrl("/admin/backoffice/foods", true)
                    .failureUrl("/admin/login?error")
            }
            .addFilterBefore(
                RateLimitFilter(rateLimitProperties, rateLimitBuckets, clientIpResolver),
                UsernamePasswordAuthenticationFilter::class.java,
            )
            .logout { logout -> logout.logoutUrl("/admin/logout").logoutSuccessUrl("/admin/login?logout") }
        return http.build()
    }

    private fun backofficeAuthenticationProvider(): DaoAuthenticationProvider {
        val provider = DaoAuthenticationProvider(UserDetailsService { username ->
            if (
                adminProperties.email.isBlank() ||
                adminProperties.secret.isBlank() ||
                username != adminProperties.email
            ) throw UsernameNotFoundException(username)
            User.withUsername(adminProperties.email).password(passwordEncoder().encode(adminProperties.secret)).roles("ADMIN").build()
        })
        provider.setPasswordEncoder(passwordEncoder())
        return provider
    }

    // swagger 경로만 Basic Auth로 별도 보호 — JWT 체인보다 먼저 매칭되도록 순서 고정
    @Bean
    @Order(1)
    fun swaggerSecurityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .securityMatcher(*SWAGGER_URLS)
            .csrf { it.disable() }
            .cors { it.configurationSource(corsConfigurationSource()) }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { it.anyRequest().authenticated() }
            .httpBasic { }

        return http.build()
    }

    @Bean
    fun swaggerUserDetailsService(): InMemoryUserDetailsManager {
        val user = User.builder()
            .username(swaggerProperties.username)
            .password(passwordEncoder().encode(swaggerProperties.password))
            .roles("SWAGGER")
            .build()
        return InMemoryUserDetailsManager(user)
    }

    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    @Order(2)
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .httpBasic { it.disable() }
            .formLogin { it.disable() }
            .logout { it.disable() }
            .cors { it.configurationSource(corsConfigurationSource()) }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { auth ->
                auth
                    .requestMatchers(*PUBLIC_URLS).permitAll()
                    .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                    .anyRequest().authenticated()
            }
            .exceptionHandling {
                it.accessDeniedHandler(customAccessDeniedHandler)
                it.authenticationEntryPoint(customAuthenticationEntryPoint)
            }
            .addFilterBefore(SensitivePathBlockFilter(), UsernamePasswordAuthenticationFilter::class.java)
            .addFilterBefore(jwtExceptionFilter, UsernamePasswordAuthenticationFilter::class.java)
            .addFilterAfter(jwtAuthenticationFilter, JwtExceptionFilter::class.java)
            .addFilterAfter(
                RateLimitFilter(rateLimitProperties, rateLimitBuckets, clientIpResolver),
                JwtAuthenticationFilter::class.java,
            )

        return http.build()
    }

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val config = CorsConfiguration().apply {
            allowedOriginPatterns = listOf("*")
            allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            allowedHeaders = listOf("*")
            allowCredentials = false
        }
        return UrlBasedCorsConfigurationSource().apply {
            registerCorsConfiguration("/**", config)
        }
    }
}
