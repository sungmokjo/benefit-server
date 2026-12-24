package com.example.benefit.privacy;

import com.example.benefit.common.response.PageMeta;
import com.example.benefit.privacy.dto.AdminSuspensionRequest;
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

    /**
     * 회원: 정지된 처리를 다시 켠다. 상황 입력을 마친 회원이면 바로 다시 판정한다. 정지 중이 아니면 아무것도 바꾸지 않는다.
     *
     * @return 내 요청 내역(최신순)
     */
    List<SuspensionRequest> resume(Long memberId);

    /** 운영자: 요청 목록(status가 null이면 전체, 오래된 순 — 기한이 급한 것부터). */
    AdminPage adminList(SuspensionRequestStatus status, int page, int size);

    /**
     * 운영자: 처리(완료·거절). RECEIVED 상태만 처리할 수 있다. 완료하면 그 회원의 처리를 정지하고({@link ProcessingSuspension})
     * 상황 정보로 만들어 둔 판정 결과를 지운다. 어느 쪽이든 회원 알림함에 결과를 알리고 감사 로그를 남긴다.
     */
    AdminSuspensionRequest process(Long requestId, SuspensionRequestProcessRequest request, String operator);

    record AdminPage(List<AdminSuspensionRequest> items, PageMeta meta) {
    }
}
