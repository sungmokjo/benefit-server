package com.example.benefit.domain.document.entity;

/** 정책의 서류 목록을 만든 쪽(policy_document_lists.origin). */
public enum DocumentListOrigin {
    /** 수집한 원문에서 자동으로 나눈 목록. 원문이 바뀌면 다시 만든다. */
    AUTO,
    /** 운영자가 저장한 목록(비운 것도 포함). 자동으로 바꾸지 않는다. */
    OPERATOR
}
