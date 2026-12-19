package com.example.benefit.domain.consent.entity;

/** 동의 항목(ONB-02). 필수 여부는 약관 버전 행(consent_terms.mandatory)이 정한다. */
public enum ConsentType {
    TERMS,
    PRIVACY_REQUIRED,
    SENSITIVE,
    NOTIFICATION,
    DOCUMENT_UPLOAD
}
