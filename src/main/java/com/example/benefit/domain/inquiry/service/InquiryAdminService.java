package com.example.benefit.domain.inquiry.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.inquiry.dto.AdminInquiryDetail;
import com.example.benefit.domain.inquiry.dto.InquiryType;
import com.example.benefit.inquiry.InquiryEntity;
import com.example.benefit.inquiry.InquiryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 1:1 문의 상세(ADM-05, API-150). 문의는 읽기만 한다. 목록과 답변은 {@code inquiry.AdminInquiryController}에 있다. */
@Service
@RequiredArgsConstructor
public class InquiryAdminService {

    private static final String TARGET_TYPE = "INQUIRY";

    private final InquiryRepository inquiryRepository;
    private final AuditLogger auditLogger;

    /** 개인정보를 가린 제목·본문만 주고, 열람한 기록을 남긴다. */
    @Transactional
    public AdminInquiryDetail view(Long inquiryId, String operator) {
        InquiryEntity inquiry = inquiryRepository.findById(inquiryId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        auditLogger.log(operator, AuditAction.INQUIRY_VIEWED, TARGET_TYPE, inquiryId.toString(), null);
        return new AdminInquiryDetail(inquiryId, InquiryType.of(inquiry.getCategory()),
                PersonalInfoMasker.mask(inquiry.getTitle()), inquiry.getStatus(), KstTime.of(inquiry.getCreatedAt()),
                AnswerDueDate.of(inquiry.getCreatedAt()), KstTime.of(inquiry.getAnsweredAt()),
                PersonalInfoMasker.mask(inquiry.getContent()), 0, inquiry.getAnswer());
    }
}
