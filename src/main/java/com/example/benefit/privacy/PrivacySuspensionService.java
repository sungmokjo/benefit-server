package com.example.benefit.privacy;

import com.example.benefit.common.response.PageMeta;
import com.example.benefit.privacy.dto.SuspensionRequest;
import com.example.benefit.privacy.dto.SuspensionRequestCreateRequest;
import com.example.benefit.privacy.dto.SuspensionRequestProcessRequest;

import java.util.List;

/**
 * 개인정보 처리 정지 요청 서비스 계약 (PRF-02).
 */
public interface PrivacySuspensionService {

    /** 회원: 요청 접수. 처리 전 요청이 이미 있으면 409. */
    SuspensionRequest create(Long memberId, SuspensionRequestCreateRequest request);

    /** 회원: 내 요청 내역(최신순). */
    List<SuspensionRequest> myRequests(Long memberId);

    /** 운영자: 요청 목록(status가 null이면 전체, 오래된 순 — 기한이 급한 것부터). */
    AdminPage adminList(SuspensionRequestStatus status, int page, int size);

    /** 운영자: 처리(완료·거절). RECEIVED 상태만 처리할 수 있다. */
    SuspensionRequest process(Long requestId, SuspensionRequestProcessRequest request);

    record AdminPage(List<SuspensionRequest> items, PageMeta meta) {
    }
}
