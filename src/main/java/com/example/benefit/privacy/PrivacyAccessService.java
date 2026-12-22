package com.example.benefit.privacy;

import com.example.benefit.privacy.dto.PrivacyOverview;
import com.example.benefit.privacy.dto.ProfileItemDeleteResponse;

/**
 * 개인정보 열람·항목 삭제 서비스 계약 (PRF-02, API-022·025).
 */
public interface PrivacyAccessService {

    /** API-022: 저장된 개인정보 항목과 수집 목적·보유기간·제3자 제공·AI 처리 위탁 여부. */
    PrivacyOverview overview(Long memberId);

    /**
     * API-025: 상황 입력 항목 하나 삭제(멱등). 지웠으면 재판정을 요청하고, 지운 항목은 '모름'으로 판정된다.
     * 회원 정보·필수 항목(출생연월 등)은 400 INVALID_INPUT — 탈퇴로 처리한다.
     */
    ProfileItemDeleteResponse deleteItem(Long memberId, String itemKey);
}
