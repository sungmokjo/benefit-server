package com.example.benefit.inquiry;

/**
 * 1:1 문의에 첫 답변이 등록됨. 알림 쪽에서 받아 회원 알림함에 남긴다.
 */
public record InquiryAnsweredEvent(Long memberId, Long inquiryId, String inquiryTitle) {
}
