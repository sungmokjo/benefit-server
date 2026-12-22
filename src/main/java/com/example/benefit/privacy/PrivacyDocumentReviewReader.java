package com.example.benefit.privacy;

import com.example.benefit.domain.documentreview.entity.DocumentReview;
import org.springframework.data.repository.Repository;

import java.time.LocalDateTime;

/** 개인정보 열람(API-022)용 서류 검토(DOC-02) 읽기 전용 조회. */
public interface PrivacyDocumentReviewReader extends Repository<DocumentReview, Long> {

    /** 보관 기간이 남은 서류 검토 수(가린 텍스트·결과를 보관 중인 업로드 서류). */
    long countByMemberIdAndExpiresAtAfter(Long memberId, LocalDateTime now);
}
