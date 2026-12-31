package com.example.benefit.application;

import com.example.benefit.application.dto.ApplicationCreateRequest;
import com.example.benefit.application.dto.ApplicationResponse;
import com.example.benefit.application.dto.ApplicationUpdateRequest;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.eligibility.service.EligibilityJobService;
import com.example.benefit.domain.memberpolicy.service.MemberApplicationStatusReader;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * {@link ApplicationService} JPA 구현체 (MY-01).
 */
@Service
@Transactional
public class ApplicationServiceImpl implements ApplicationService {

    /** 회원이 남길 수 있는 신청 이력 수. 잠그지 않고 세므로 똑같은 때에 여러 개를 넣으면 조금 넘을 수 있다. */
    static final int MAX_APPLICATIONS = 500;

    private final ApplicationRepository repository;
    private final PolicyRepository policyRepository;
    private final EligibilityJobService eligibilityJobService;

    public ApplicationServiceImpl(ApplicationRepository repository, PolicyRepository policyRepository,
                                  EligibilityJobService eligibilityJobService) {
        this.policyRepository = policyRepository;
        this.repository = repository;
        this.eligibilityJobService = eligibilityJobService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationResponse> list(Long memberId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        List<ApplicationEntity> applications = repository.findByMemberId(memberId, pageable).stream().toList();
        Map<Long, String> names = policyNames(applications.stream().map(ApplicationEntity::getPolicyId).distinct().toList());
        return applications.stream().map(application -> toResponse(application, names)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long count(Long memberId) {
        return repository.countByMemberId(memberId);
    }

    @Override
    public ApplicationResponse create(Long memberId, ApplicationCreateRequest request) {
        if (!policyRepository.existsById(request.policyId())) {
            throw new ApiException(ErrorCode.POLICY_NOT_FOUND);
        }
        if (repository.countByMemberId(memberId) >= MAX_APPLICATIONS) {
            throw new ApiException(ErrorCode.RECORD_LIMIT_EXCEEDED);
        }
        ApplicationStatus status = request.status() != null ? request.status() : ApplicationStatus.PREPARING;
        ApplicationEntity saved = repository.save(ApplicationEntity.create(
                memberId, request.policyId(), status, request.appliedAt(), request.memo()));
        if (MemberApplicationStatusReader.isTracked(status)) {
            eligibilityJobService.trackedPoliciesChanged(memberId);
        }
        return toResponse(saved, policyNames(List.of(saved.getPolicyId())));
    }

    @Override
    public ApplicationResponse update(Long memberId, Long applicationId, ApplicationUpdateRequest request) {
        ApplicationEntity entity = repository.findByIdAndMemberId(applicationId, memberId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        boolean wasTracked = MemberApplicationStatusReader.isTracked(entity.getStatus());
        entity.applyPatch(request.status(), request.appliedAt(), request.memo());
        if (wasTracked != MemberApplicationStatusReader.isTracked(entity.getStatus())) {
            eligibilityJobService.trackedPoliciesChanged(memberId);
        }
        return toResponse(entity, policyNames(List.of(entity.getPolicyId())));
    }

    @Override
    public void delete(Long memberId, Long applicationId) {
        // 멱등: 소유한 건이 있으면 삭제, 없으면 조용히 통과.
        repository.findByIdAndMemberId(applicationId, memberId).ifPresent(entity -> {
            repository.delete(entity);
            if (MemberApplicationStatusReader.isTracked(entity.getStatus())) {
                eligibilityJobService.trackedPoliciesChanged(memberId);
            }
        });
    }

    private Map<Long, String> policyNames(List<Long> policyIds) {
        return policyIds.isEmpty() ? Map.of() : policyRepository.findByIdIn(policyIds).stream()
                .collect(Collectors.toMap(Policy::getId, Policy::getName));
    }

    private static ApplicationResponse toResponse(ApplicationEntity e, Map<Long, String> policyNames) {
        return new ApplicationResponse(
                e.getId(),
                e.getPolicyId(),
                policyNames.get(e.getPolicyId()), // 정책이 지워졌으면 null
                e.getStatus(),
                e.getStatus().label(),
                e.getAppliedAt(),
                e.getMemo(),
                e.getCreatedAt(),
                e.getUpdatedAt());
    }
}
