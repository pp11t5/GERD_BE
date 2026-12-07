package com.gerd.global.storage

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import java.net.URI

@Configuration
class StorageConfig(
    @Value("\${inquiry.storage.endpoint:}") private val endpoint: String,
    @Value("\${inquiry.storage.region:auto}") private val region: String,
    @Value("\${inquiry.storage.access-key:}") private val accessKey: String,
    @Value("\${inquiry.storage.secret-key:}") private val secretKey: String,
) {
    private fun credentials(): AwsCredentialsProvider =
        if (accessKey.isNotBlank() && secretKey.isNotBlank()) {
            StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey))
        } else {
            DefaultCredentialsProvider.create()
        }

    @Bean
    fun inquiryS3Client(): S3Client =
        S3Client
            .builder()
            .region(Region.of(region))
            .credentialsProvider(credentials())
            .apply {
                if (endpoint.isNotBlank()) endpointOverride(URI.create(endpoint))
            }.build()

    @Bean
    fun inquiryS3Presigner(): S3Presigner =
        S3Presigner
            .builder()
            .region(Region.of(region))
            .credentialsProvider(credentials())
            .apply {
                if (endpoint.isNotBlank()) endpointOverride(URI.create(endpoint))
            }.build()
}
