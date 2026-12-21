package com.example.benefit.application;

import com.example.benefit.application.dto.ApplicationCreateRequest;
import com.example.benefit.application.dto.ApplicationResponse;
import com.example.benefit.application.dto.ApplicationUpdateRequest;

import java.util.List;

/**
 * 신청 이력 서비스 계약 (MY-01). 구현체는 현재 스텁.
 */
public interface ApplicationService {

    /** API-060: 내 신청 이력 목록(페이지). */
    List<ApplicationResponse> list(Long memberId, int page, int size);

    /** API-060: 전체 건수(meta용). */
    long count(Long memberId);

    /** API-061: 신청 이력 추가. */
    ApplicationResponse create(Long memberId, ApplicationCreateRequest request);

    /** API-062: 신청 상태 변경(보낸 필드만). */
    ApplicationResponse update(Long memberId, Long applicationId, ApplicationUpdateRequest request);

    /** API-063: 신청 이력 삭제(멱등). */
    void delete(Long memberId, Long applicationId);
}
