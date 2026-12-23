package com.example.benefit.domain.document.dto;

import java.util.List;

/**
 * 정책 서류로 고를 수 있는 서류(서류 마스터) 목록.
 */
public record DocumentMastersResponse(List<Item> documents) {

    public record Item(Long documentId, String name, String issuer, String issueUrl) {
    }
}
