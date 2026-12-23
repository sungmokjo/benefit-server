package com.example.benefit.application;

import com.example.benefit.application.dto.ApplicationCreateRequest;
import com.example.benefit.application.dto.ApplicationResponse;
import com.example.benefit.application.dto.ApplicationUpdateRequest;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * {@link ApplicationService} JPA 구현체 (MY-01).
 */
@Service
@Transactional
public class ApplicationServiceImpl implements ApplicationService {

    private final ApplicationRepository repository;
    private final PolicyRepository policyRepository;

    public ApplicationServiceImpl(ApplicationRepository repository, PolicyRepository policyRepository) {
        this.policyRepository = policyRepository;
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationResponse> list(Long memberId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return repository.findByMemberId(memberId, pageable).stream()
                .map(ApplicationServiceImpl::toResponse)
                .toList();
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
        ApplicationStatus status = request.status() != null ? request.status() : ApplicationStatus.PREPARING;
        ApplicationEntity saved = repository.save(ApplicationEntity.create(
                memberId, request.policyId(), status, request.appliedAt(), request.memo()));
        return toResponse(saved);
    }

    @Override
    public ApplicationResponse update(Long memberId, Long applicationId, ApplicationUpdateRequest request) {
        ApplicationEntity entity = repository.findByIdAndMemberId(applicationId, memberId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        entity.applyPatch(request.status(), request.appliedAt(), request.memo());
        return toResponse(entity);
    }

    @Override
    public void delete(Long memberId, Long applicationId) {
        // 멱등: 소유한 건이 있으면 삭제, 없으면 조용히 통과.
        repository.findByIdAndMemberId(applicationId, memberId).ifPresent(repository::delete);
    }

    private static ApplicationResponse toResponse(ApplicationEntity e) {
        return new ApplicationResponse(
                e.getId(),
                e.getPolicyId(),
                null, // policyName은 정책 도메인 연동 시 채운다.
                e.getStatus(),
                e.getStatus().label(),
                e.getAppliedAt(),
                e.getMemo(),
                e.getCreatedAt(),
                e.getUpdatedAt());
    }
}
