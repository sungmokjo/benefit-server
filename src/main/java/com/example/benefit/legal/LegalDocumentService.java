package com.example.benefit.legal;

import com.example.benefit.legal.dto.LegalDocument;
import com.example.benefit.legal.dto.LegalDocumentCreateRequest;
import com.example.benefit.legal.dto.LegalDocumentVersion;

import java.util.List;

/**
 * 약관·정책 문서 서비스 계약.
 */
public interface LegalDocumentService {

    /** API-126: 문서 조회. version이 null이면 현재 시행 중인 버전. 없으면 404. */
    LegalDocument get(LegalDocumentType type, String version);

    /** API-127: 버전 목록(시행 예정 포함, 최신순). */
    List<LegalDocumentVersion> versions(LegalDocumentType type);

    /** 운영자: 새 버전 등록. 같은 (type, version)이 있으면 409, 시행일이 과거면 400. */
    LegalDocument create(LegalDocumentCreateRequest request);
}
