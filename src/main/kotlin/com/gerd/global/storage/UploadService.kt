package com.gerd.global.storage

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.HeadObjectRequest
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.S3Exception
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest
import java.time.Duration

@Service
class UploadService(
    private val s3Client: S3Client,
    private val s3Presigner: S3Presigner,
    @Value("\${inquiry.storage.bucket:}") private val bucket: String,
) {
    fun isConfigured(): Boolean = bucket.isNotBlank()

    fun presignPut(
        key: String,
        contentType: String,
        contentLength: Long,
        duration: Duration,
    ): String {
        val request =
            PutObjectRequest
                .builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .contentLength(contentLength)
                .build()
        return s3Presigner
            .presignPutObject(
                PutObjectPresignRequest
                    .builder()
                    .signatureDuration(duration)
                    .putObjectRequest(request)
                    .build(),
            ).url()
            .toString()
    }

    fun head(key: String): UploadMetadata? =
        try {
            val objectMetadata =
                s3Client.headObject(
                    HeadObjectRequest
                        .builder()
                        .bucket(bucket)
                        .key(key)
                        .build(),
                )
            UploadMetadata(objectMetadata.contentLength(), objectMetadata.contentType())
        } catch (_: S3Exception) {
            null
        }

    fun presignGet(
        key: String,
        duration: Duration,
    ): String =
        s3Presigner
            .presignGetObject(
                GetObjectPresignRequest
                    .builder()
                    .signatureDuration(duration)
                    .getObjectRequest(
                        GetObjectRequest
                            .builder()
                            .bucket(bucket)
                            .key(key)
                            .build(),
                    ).build(),
            ).url()
            .toString()

    fun delete(key: String) {
        s3Client.deleteObject(
            DeleteObjectRequest
                .builder()
                .bucket(bucket)
                .key(key)
                .build(),
        )
    }
}

data class UploadMetadata(
    val contentLength: Long,
    val contentType: String?,
)
