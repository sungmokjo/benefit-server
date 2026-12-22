package com.example.benefit.domain.consent.entity;

/** 동의 항목(ONB-02). 필수 여부는 약관 버전 행(consent_terms.mandatory)이 정한다. 순서는 가입 약관 화면 순서다. */
public enum ConsentType {
    TERMS,
    PRIVACY_REQUIRED,
    /** 가입 화면의 '[필수] 만 14세 이상입니다' 확인. */
    AGE_14_OR_OLDER,
    SENSITIVE,
    DOCUMENT_UPLOAD,
    NOTIFICATION
}
