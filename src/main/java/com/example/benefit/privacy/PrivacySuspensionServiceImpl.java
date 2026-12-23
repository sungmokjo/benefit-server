package com.example.benefit.privacy;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.privacy.dto.SuspensionRequest;
import com.example.benefit.privacy.dto.SuspensionRequestCreateRequest;
import com.example.benefit.privacy.dto.SuspensionRequestProcessRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * {@link PrivacySuspensionService} JPA 구현체.
 */
@Service
@Transactional
public class PrivacySuspensionServiceImpl implements PrivacySuspensionService {

    private static final int MAX_SIZE = 50;
    private static final Sort ADMIN_ORDER = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));

    private final PrivacySuspensionRequestRepository repository;
    private final MemberRepository memberRepository;

    public PrivacySuspensionServiceImpl(PrivacySuspensionRequestRepository repository,
                                        MemberRepository memberRepository) {
        this.repository = repository;
        this.memberRepository = memberRepository;
    }

    @Override
    public SuspensionRequest create(Long memberId, SuspensionRequestCreateRequest request) {
        memberRepository.lock(memberId);
        if (repository.existsByMemberIdAndStatus(memberId, SuspensionRequestStatus.RECEIVED)) {
            throw new ApiException(ErrorCode.SUSPENSION_REQUEST_IN_PROGRESS);
        }
        return toDto(repository.save(PrivacySuspensionRequestEntity.create(memberId, request.content().trim())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SuspensionRequest> myRequests(Long memberId) {
        return repository.findByMemberIdOrderByCreatedAtDescIdDesc(memberId).stream()
                .map(PrivacySuspensionServiceImpl::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminPage adminList(SuspensionRequestStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        PageRequest pageable = PageRequest.of(safePage, safeSize, ADMIN_ORDER);
        Page<PrivacySuspensionRequestEntity> result = status == null
                ? repository.findAll(pageable)
                : repository.findByStatus(status, pageable);
        return new AdminPage(
                result.getContent().stream().map(PrivacySuspensionServiceImpl::toDto).toList(),
                PageMeta.of(safePage, safeSize, result.getTotalElements()));
    }

    @Override
    public SuspensionRequest process(Long requestId, SuspensionRequestProcessRequest request) {
        if (request.status() == SuspensionRequestStatus.RECEIVED) {
            throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                    List.of(new ApiException.FieldError("status", "FORMAT", "COMPLETED 또는 REJECTED로 보내 주세요")));
        }
        PrivacySuspensionRequestEntity entity = repository.findById(requestId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (entity.getStatus() != SuspensionRequestStatus.RECEIVED) {
            throw new ApiException(ErrorCode.SUSPENSION_REQUEST_ALREADY_PROCESSED);
        }
        entity.process(request.status(), request.resultMessage().trim());
        return toDto(entity);
    }

    private static SuspensionRequest toDto(PrivacySuspensionRequestEntity e) {
        return new SuspensionRequest(e.getId(), e.getContent(), e.getStatus(), e.getResultMessage(),
                KstTime.of(e.getCreatedAt()), KstTime.of(e.getDueAt()), KstTime.of(e.getProcessedAt()));
    }
}
