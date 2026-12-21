package com.example.benefit.received;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.received.dto.ReceivedBenefit;
import com.example.benefit.received.dto.ReceivedBenefitCreateRequest;
import com.example.benefit.received.dto.ReceivedBenefitUpdateRequest;
import com.example.benefit.received.dto.ReceivedBenefitsResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * {@link ReceivedBenefitService} JPA 구현체 (MY-02).
 */
@Service
@Transactional
public class ReceivedBenefitServiceImpl implements ReceivedBenefitService {

    private final ReceivedBenefitRepository repository;

    public ReceivedBenefitServiceImpl(ReceivedBenefitRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivedBenefitsResponse list(Long memberId) {
        List<ReceivedBenefit> items = repository.findByMemberIdOrderByReceivedAtDescIdDesc(memberId).stream()
                .map(ReceivedBenefitServiceImpl::toDto)
                .toList();
        long totalAmount = items.stream().mapToLong(ReceivedBenefit::amount).sum();
        return new ReceivedBenefitsResponse(totalAmount, items);
    }

    @Override
    public ReceivedBenefit create(Long memberId, ReceivedBenefitCreateRequest request) {
        ReceivedBenefitEntity saved = repository.save(ReceivedBenefitEntity.create(
                memberId, request.policyId(), request.policyName(),
                request.amount(), request.receivedAt(), request.memo()));
        return toDto(saved);
    }

    @Override
    public ReceivedBenefit update(Long memberId, Long receivedId, ReceivedBenefitUpdateRequest request) {
        ReceivedBenefitEntity entity = repository.findByIdAndMemberId(receivedId, memberId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        entity.applyPatch(request.amount(), request.receivedAt(), request.memo());
        return toDto(entity);
    }

    @Override
    public void delete(Long memberId, Long receivedId) {
        // 멱등: 소유한 건이 있으면 삭제, 없으면 조용히 통과.
        repository.findByIdAndMemberId(receivedId, memberId).ifPresent(repository::delete);
    }

    private static ReceivedBenefit toDto(ReceivedBenefitEntity e) {
        return new ReceivedBenefit(
                e.getId(),
                e.getPolicyId(),
                e.getPolicyName(),
                e.getAmount(),
                e.getReceivedAt(),
                e.getMemo(),
                e.getCreatedAt(),
                e.getUpdatedAt());
    }
}
