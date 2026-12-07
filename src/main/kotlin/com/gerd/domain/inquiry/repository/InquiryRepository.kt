package com.gerd.domain.inquiry.repository

import com.gerd.domain.inquiry.entity.Inquiry
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable

interface InquiryRepository : JpaRepository<Inquiry, Long> {
    fun findAllByOrderByIdDesc(pageable: Pageable): Page<Inquiry>
}
