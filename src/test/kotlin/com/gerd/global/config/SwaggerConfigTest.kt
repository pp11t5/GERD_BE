package com.gerd.global.config

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.Paths
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.io.ClassPathResource

class SwaggerConfigTest {
    private fun runner(profile: String) =
        ApplicationContextRunner()
            .withUserConfiguration(SwaggerConfig::class.java)
            .withPropertyValues("spring.profiles.active=$profile")

    @Nested
    inner class AdminGroupProfile {
        @ParameterizedTest
        @ValueSource(strings = ["prod", "staging"])
        fun `운영과 스테이징에서는 admin 그룹을 등록하지 않는다`(profile: String) {
            runner(profile).run { context ->
                assertThat(context).hasBean("defaultApiGroup")
                assertThat(context).doesNotHaveBean("adminApiGroup")
            }
        }

        @ParameterizedTest
        @ValueSource(strings = ["local", "test"])
        fun `로컬과 테스트에서는 admin 그룹을 등록한다`(profile: String) {
            runner(profile).run { context ->
                assertThat(context).hasBean("adminApiGroup")
            }
        }
    }

    @Nested
    inner class AdminGroupSecurity {
        private fun operation() = Operation()

        private fun openApi(): OpenAPI =
            OpenAPI().paths(
                Paths()
                    .addPathItem("/api/v1/admin/inquiries", PathItem().get(operation()).post(operation()))
                    .addPathItem("/api/v1/admin/foods/{id}/promote", PathItem().post(operation()))
                    .addPathItem("/api/v1/auth/admin/login", PathItem().post(operation())),
            )

        @Test
        fun `admin 그룹의 모든 operation에 Bearer 인증을 적용하고 로그인은 제외한다`() {
            runner("local").run { context ->
                val group = context.getBean("adminApiGroup", org.springdoc.core.models.GroupedOpenApi::class.java)
                val openApi = openApi()

                group.openApiCustomizers.forEach { it.customise(openApi) }

                val paths = openApi.paths
                val secured =
                    listOf("/api/v1/admin/inquiries", "/api/v1/admin/foods/{id}/promote")
                        .flatMap { paths[it]!!.readOperations() }
                assertThat(secured).hasSize(3)
                assertThat(secured).allSatisfy { assertThat(it.security.single()).containsKey("BearerAuth") }

                val login = paths["/api/v1/auth/admin/login"]!!.readOperations().single()
                assertThat(login.security).isNullOrEmpty()
            }
        }
    }

    @Nested
    inner class DefaultDocsExclusion {
        private fun excludedPaths(profile: String): String? =
            YamlPropertiesFactoryBean()
                .apply { setResources(ClassPathResource("application-$profile.yml")) }
                .`object`
                ?.getProperty("springdoc.paths-to-exclude")

        @ParameterizedTest
        @ValueSource(strings = ["prod", "staging"])
        fun `운영과 스테이징 기본 문서에서 관리자 경로를 제외한다`(profile: String) {
            assertThat(excludedPaths(profile).orEmpty().split(","))
                .containsExactlyInAnyOrder("/api/v1/admin/**", "/api/v1/auth/admin/**")
        }

        @Test
        fun `로컬 프로필은 기본 문서에서 경로를 제외하지 않는다`() {
            assertThat(excludedPaths("local")).isNull()
        }
    }
}
