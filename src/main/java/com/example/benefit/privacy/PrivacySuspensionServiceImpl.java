package com.example.benefit.privacy;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.consent.service.ReJudgmentRequester;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.privacy.dto.AdminSuspensionRequest;
import com.example.benefit.privacy.dto.SuspensionRequest;
import com.example.benefit.privacy.dto.SuspensionRequestCreateRequest;
import com.example.benefit.privacy.dto.SuspensionRequestProcessRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link PrivacySuspensionService} JPA 구현체.
 */
@Service
@Transactional
public class PrivacySuspensionServiceImpl implements PrivacySuspensionService {

    /** 감사 로그의 대상 종류. */
    static final String AUDIT_TARGET = "PRIVACY_SUSPENSION_REQUEST";
    private static final String RESUMED = "PROCESSING_RESUMED";
    private static final int MAX_SIZE = 50;
    private static final Sort ADMIN_ORDER = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));

    private final PrivacySuspensionRequestRepository repository;
    private final MemberRepository memberRepository;
    private final SuspendedDataPurger purger;
    private final ReJudgmentRequester reJudgmentRequester;
    private final AuditLogger auditLogger;
    private final ApplicationEventPublisher eventPublisher;

    public PrivacySuspensionServiceImpl(PrivacySuspensionRequestRepository repository,
                                        MemberRepository memberRepository,
                                        SuspendedDataPurger purger,
                                        ReJudgmentRequester reJudgmentRequester,
                                        AuditLogger auditLogger,
                                        ApplicationEventPublisher eventPublisher) {
        this.repository = repository;
        this.memberRepository = memberRepository;
        this.purger = purger;
        this.reJudgmentRequester = reJudgmentRequester;
        this.auditLogger = auditLogger;
        this.eventPublisher = eventPublisher;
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
    public List<SuspensionRequest> resume(Long memberId) {
        memberRepository.lock(memberId);
        List<PrivacySuspensionRequestEntity> suspending =
                repository.findByMemberIdAndStatusAndResumedAtIsNull(memberId, SuspensionRequestStatus.COMPLETED);
        if (!suspending.isEmpty()) {
            suspending.forEach(PrivacySuspensionRequestEntity::resume);
            reJudgmentRequester.request(memberId, RESUMED);
        }
        return myRequests(memberId);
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
                toAdminDtos(result.getContent()),
                PageMeta.of(safePage, safeSize, result.getTotalElements()));
    }

    @Override
    public AdminSuspensionRequest process(Long requestId, SuspensionRequestProcessRequest request, String operator) {
        if (request.status() == SuspensionRequestStatus.RECEIVED) {
            throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                    List.of(new ApiException.FieldError("status", "FORMAT", "COMPLETED 또는 REJECTED로 보내 주세요")));
        }
        // AI 예시처럼 이 회원 행을 잠그고 정지 여부를 본 뒤 저장하는 기능과 겹쳐, 지운 뒤에 다시 저장되지 않게 한다.
        // 탈퇴와 같은 순서(회원 → 요청)로 잠가 서로 기다리지 않게 한다
        repository.findMemberIdById(requestId).ifPresent(memberRepository::lock);
        PrivacySuspensionRequestEntity entity = repository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        if (entity.getStatus() != SuspensionRequestStatus.RECEIVED) {
            throw new ApiException(ErrorCode.SUSPENSION_REQUEST_ALREADY_PROCESSED);
        }
        entity.process(request.status(), request.resultMessage().trim());
        if (request.status() == SuspensionRequestStatus.COMPLETED) {
            purger.purge(entity.getMemberId());
        }
        auditLogger.log(operator, AuditAction.PRIVACY_SUSPENSION_PROCESSED, AUDIT_TARGET, requestId.toString(),
                request.status().name());
        eventPublisher.publishEvent(new PrivacySuspensionProcessedEvent(entity.getMemberId(), requestId, request.status()));
        return toAdminDtos(List.of(entity)).getFirst();
    }

    private List<AdminSuspensionRequest> toAdminDtos(List<PrivacySuspensionRequestEntity> requests) {
        Map<Long, String> names = new HashMap<>();
        for (Member member : memberRepository.findAllById(requests.stream()
                .map(PrivacySuspensionRequestEntity::getMemberId).distinct().toList())) {
            names.put(member.getId(), member.getName());
        }
        return requests.stream()
                .map(e -> new AdminSuspensionRequest(e.getId(), e.getMemberId(), names.get(e.getMemberId()), e.getContent(),
                        e.getStatus(), e.getResultMessage(), KstTime.of(e.getCreatedAt()), KstTime.of(e.getDueAt()),
                        KstTime.of(e.getProcessedAt()), KstTime.of(e.getResumedAt())))
                .toList();
    }

    private static SuspensionRequest toDto(PrivacySuspensionRequestEntity e) {
        return new SuspensionRequest(e.getId(), e.getContent(), e.getStatus(), e.getResultMessage(),
                KstTime.of(e.getCreatedAt()), KstTime.of(e.getDueAt()), KstTime.of(e.getProcessedAt()),
                KstTime.of(e.getResumedAt()));
    }
}
