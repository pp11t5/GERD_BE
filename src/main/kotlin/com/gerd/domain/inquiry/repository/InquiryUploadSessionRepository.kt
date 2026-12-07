package com.gerd.domain.inquiry.repository

import com.gerd.domain.inquiry.entity.InquiryUploadSession
import org.springframework.data.jpa.repository.JpaRepository

interface InquiryUploadSessionRepository : JpaRepository<InquiryUploadSession, Long>
