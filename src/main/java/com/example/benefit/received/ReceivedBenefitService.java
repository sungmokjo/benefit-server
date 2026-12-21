package com.example.benefit.received;

import com.example.benefit.received.dto.ReceivedBenefit;
import com.example.benefit.received.dto.ReceivedBenefitCreateRequest;
import com.example.benefit.received.dto.ReceivedBenefitUpdateRequest;
import com.example.benefit.received.dto.ReceivedBenefitsResponse;

/**
 * 실제 수령 혜택 서비스 계약 (MY-02). 구현체는 현재 스텁.
 */
public interface ReceivedBenefitService {

    /** API-064: 수령 혜택 목록·누적액. */
    ReceivedBenefitsResponse list(Long memberId);

    /** API-065: 수령 혜택 추가. */
    ReceivedBenefit create(Long memberId, ReceivedBenefitCreateRequest request);

    /** API-066: 수령 혜택 수정(보낸 필드만). */
    ReceivedBenefit update(Long memberId, Long receivedId, ReceivedBenefitUpdateRequest request);

    /** API-067: 수령 혜택 삭제(멱등). */
    void delete(Long memberId, Long receivedId);
}
