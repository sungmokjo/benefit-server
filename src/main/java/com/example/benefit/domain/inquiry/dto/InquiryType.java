package com.example.benefit.domain.inquiry.dto;

import com.example.benefit.inquiry.InquiryCategory;

/** 운영자 화면의 문의 유형(A10). 문의 등록(API-124)이 저장하는 분류와 이름이 달라 바꿔서 준다. */
public enum InquiryType {
    /** 판정 결과 */
    RESULT,
    /** 정책 정보 오류 */
    POLICY,
    /** 회원·계정 */
    ACCOUNT,
    /** 개인정보 */
    PRIVACY,
    /** 기타 */
    ETC;

    /** 분류가 새로 생겨도 깨지지 않게 이름으로 찾고, 모르는 분류는 기타로 둔다. */
    public static InquiryType of(InquiryCategory category) {
        return switch (category.name()) {
            case "JUDGMENT", "RESULT" -> RESULT;
            case "BENEFIT", "POLICY" -> POLICY;
            case "ACCOUNT" -> ACCOUNT;
            case "PRIVACY" -> PRIVACY;
            default -> ETC;
        };
    }
}
