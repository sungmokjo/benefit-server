package com.example.benefit.domain.inquiry.dto;

import com.example.benefit.inquiry.InquiryStatus;
import java.time.OffsetDateTime;

/**
 * API-150 문의 상세. 문의한 회원의 이름·이메일·회원 ID는 주지 않는다.
 *
 * @param maskedTitle 전화번호·이메일·주민등록번호·계좌번호를 [가린 정보]로 바꾼 제목
 * @param dueAt 답변 기한(접수 다음 날부터 평일 2일째 되는 날의 끝)
 * @param answeredAt 답변 전이면 null
 * @param maskedBody 제목과 같은 방식으로 가린 본문
 * @param attachmentCount 첨부 개수. 문의에는 아직 첨부를 받지 않아 늘 0
 * @param answer 답변 전이면 null
 */
public record AdminInquiryDetail(
        Long inquiryId,
        InquiryType type,
        String maskedTitle,
        InquiryStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime dueAt,
        OffsetDateTime answeredAt,
        String maskedBody,
        int attachmentCount,
        String answer) {
}
