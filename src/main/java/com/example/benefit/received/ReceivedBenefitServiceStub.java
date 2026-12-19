package com.example.benefit.received;

import com.example.benefit.received.dto.ReceivedBenefit;
import com.example.benefit.received.dto.ReceivedBenefitCreateRequest;
import com.example.benefit.received.dto.ReceivedBenefitUpdateRequest;
import com.example.benefit.received.dto.ReceivedBenefitsResponse;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * {@link ReceivedBenefitService} 스텁. 영속화 전까지 계약 확인용.
 */
@Service
public class ReceivedBenefitServiceStub implements ReceivedBenefitService {

    @Override
    public ReceivedBenefitsResponse list(Long memberId) {
        // TODO: 회원 수령 혜택 조회 + 누적액 합산
        return new ReceivedBenefitsResponse(0L, List.of());
    }

    @Override
    public ReceivedBenefit create(Long memberId, ReceivedBenefitCreateRequest request) {
        // TODO: 수령 혜택 저장
        OffsetDateTime now = OffsetDateTime.now();
        return new ReceivedBenefit(
                1L, request.policyId(), request.policyName(), request.amount(),
                request.receivedAt(), request.memo(), now, now);
    }

    @Override
    public ReceivedBenefit update(Long memberId, Long receivedId, ReceivedBenefitUpdateRequest request) {
        // TODO: 소유 검증 후 보낸 필드만 수정
        return new ReceivedBenefit(
                receivedId, null, null, request.amount(),
                request.receivedAt(), request.memo(), null, OffsetDateTime.now());
    }

    @Override
    public void delete(Long memberId, Long receivedId) {
        // TODO: 소유 검증 후 삭제(멱등)
    }
}
