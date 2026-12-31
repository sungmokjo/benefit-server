package com.example.benefit.received;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.domain.eligibility.service.EligibilityJobService;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.received.dto.ReceivedBenefit;
import com.example.benefit.received.dto.ReceivedBenefitCreateRequest;
import com.example.benefit.received.dto.ReceivedBenefitUpdateRequest;
import com.example.benefit.received.dto.ReceivedBenefitsResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * {@link ReceivedBenefitService} JPA 구현체 (MY-02).
 */
@Service
@Transactional
public class ReceivedBenefitServiceImpl implements ReceivedBenefitService {

    /** 회원이 남길 수 있는 받은 지원 수. 목록을 한 번에 다 주므로 끝없이 늘지 않게 한다. */
    static final int MAX_RECEIVED_BENEFITS = 500;

    private final ReceivedBenefitRepository repository;
    private final PolicyRepository policyRepository;
    private final EligibilityJobService eligibilityJobService;

    public ReceivedBenefitServiceImpl(ReceivedBenefitRepository repository, PolicyRepository policyRepository,
                                      EligibilityJobService eligibilityJobService) {
        this.repository = repository;
        this.policyRepository = policyRepository;
        this.eligibilityJobService = eligibilityJobService;
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivedBenefitsResponse list(Long memberId) {
        List<ReceivedBenefit> items = repository.findByMemberIdOrderByReceivedAtDescIdDesc(memberId).stream()
                .map(ReceivedBenefitServiceImpl::toDto)
                .toList();
        long totalAmount = items.stream().map(ReceivedBenefit::amount).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
        return new ReceivedBenefitsResponse(totalAmount, items);
    }

    @Override
    public ReceivedBenefit create(Long memberId, ReceivedBenefitCreateRequest request) {
        String name = nameOf(request);
        if (name == null && request.amount() == null) {
            throw ApiException.invalidField("policyName", FieldErrorReason.REQUIRED, "받은 지원을 고르거나 이름을 입력해 주세요");
        }
        if (repository.countByMemberId(memberId) >= MAX_RECEIVED_BENEFITS) {
            throw new ApiException(ErrorCode.RECORD_LIMIT_EXCEEDED);
        }
        ReceivedBenefitEntity saved = repository.save(ReceivedBenefitEntity.create(
                memberId, request.policyId(), name, request.amount(), request.receivedAt(), request.memo()));
        rejudgeIfKnown(saved);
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
        repository.findByIdAndMemberId(receivedId, memberId).ifPresent(entity -> {
            repository.delete(entity);
            if (entity.getPolicyId() == null && entity.getPolicyName() != null) {
                eligibilityJobService.receivedNameRemoved(memberId, entity.getPolicyName().strip());
            } else {
                rejudgeIfKnown(entity);
            }
        });
    }

    /** 저장할 이름. 보내지 않았으면 고른 정책의 이름이고, 정책도 고르지 않았으면 null. 없는 정책을 골랐으면 404. */
    private String nameOf(ReceivedBenefitCreateRequest request) {
        String policyName = request.policyId() == null ? null : policyRepository.getById(request.policyId()).getName();
        return request.policyName() == null || request.policyName().isBlank() ? policyName : request.policyName().strip();
    }

    /** 고른 정책이나 적은 이름이 있으면 중복 수혜 판정에 쓰인다. 금액만 적은 기록은 무엇을 받았는지 모른다. */
    private void rejudgeIfKnown(ReceivedBenefitEntity entity) {
        if (entity.getPolicyId() != null || entity.getPolicyName() != null) {
            eligibilityJobService.trackedPoliciesChanged(entity.getMemberId());
        }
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
