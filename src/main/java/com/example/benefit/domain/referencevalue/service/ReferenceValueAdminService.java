package com.example.benefit.domain.referencevalue.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.security.OperatorNames;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueApproveResponse.ReJudgmentQueued;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueApproveResponse;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueCreateRequest.RowRequest;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueCreateRequest;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueCreateResponse;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueDetailResponse;
import com.example.benefit.domain.referencevalue.dto.ReferenceValueListResponse;
import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;
import com.example.benefit.domain.referencevalue.entity.ReferenceType;
import com.example.benefit.domain.referencevalue.entity.ReferenceValue;
import com.example.benefit.domain.referencevalue.entity.ReferenceValueRow;
import com.example.benefit.domain.referencevalue.repository.ReferenceValueRepository;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 판정 기준값 관리(INC-03, API-076~078). 등록하면 초안이고, 등록자와 다른 운영자가 승인해야 판정에 쓴다.
 */
@Service
@RequiredArgsConstructor
public class ReferenceValueAdminService {

    private final ReferenceValueRepository referenceValueRepository;
    private final OperatorNames operatorNames;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditLogger auditLogger;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ReferenceValueListResponse list(ReferenceType refType, Integer year, ReferenceStatus status) {
        List<ReferenceValueListResponse.Item> items = referenceValueRepository.findAll().stream()
                .filter(value -> refType == null || value.getRefType() == refType)
                .filter(value -> year == null || value.getYear() == year)
                .filter(value -> status == null || value.getStatus() == status)
                .sorted(Comparator.comparing(ReferenceValue::getRefType)
                        .thenComparing(ReferenceValue::getYear, Comparator.reverseOrder())
                        .thenComparing(ReferenceValue::getId, Comparator.reverseOrder()))
                .map(value -> ReferenceValueListResponse.Item.from(value, operatorNames.of(value.getCreatedBy()),
                        operatorNames.of(value.getApprovedBy())))
                .toList();
        return new ReferenceValueListResponse(items);
    }

    @Transactional(readOnly = true)
    public ReferenceValueDetailResponse get(Long referenceId) {
        return referenceValueRepository.findById(referenceId)
                .map(value -> ReferenceValueDetailResponse.from(value, operatorNames.of(value.getCreatedBy()),
                        operatorNames.of(value.getApprovedBy())))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    @Transactional
    public ReferenceValueCreateResponse create(ReferenceValueCreateRequest request, String operator) {
        requireEvidence(request);
        if (request.effectiveFrom().isAfter(request.effectiveTo())) {
            throw ApiException.invalidField("effectiveTo", FieldErrorReason.RANGE, "적용 종료일은 시작일보다 빠를 수 없어요");
        }
        String sourceUrl = request.sourceUrl().strip();
        if (!isWebUrl(sourceUrl)) {
            throw ApiException.invalidField("sourceUrl", FieldErrorReason.FORMAT, "출처 URL은 http 또는 https 주소로 넣어 주세요");
        }
        List<ReferenceValueRow> rows = toRows(request.refType(), request.rows());

        boolean overlapsActive = referenceValueRepository
                .findByRefTypeAndStatus(request.refType(), ReferenceStatus.ACTIVE).stream()
                .anyMatch(active -> active.overlaps(request.effectiveFrom(), request.effectiveTo()));
        if (overlapsActive) {
            throw new ApiException(ErrorCode.REFERENCE_PERIOD_OVERLAP);
        }

        ReferenceValue saved = referenceValueRepository.save(ReferenceValue.draft(
                request.refType(), request.year(), rows, request.effectiveFrom(), request.effectiveTo(),
                sourceUrl, request.announcedAt(), operator, LocalDateTime.now(clock)));
        return new ReferenceValueCreateResponse(saved.getId(), saved.getStatus());
    }

    @Transactional
    public ReferenceValueApproveResponse approve(Long referenceId, String approver) {
        ReferenceType refType = referenceValueRepository.findRefTypeById(referenceId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        // 같은 유형을 잠근 뒤의 최신 상태로 판단해야 겹치는 초안 두 개가 동시에 승인되지 않는다.
        List<ReferenceValue> sameType = referenceValueRepository.lockAllByRefType(refType);
        ReferenceValue target = sameType.stream()
                .filter(value -> value.getId().equals(referenceId))
                .findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));

        if (target.getCreatedBy().equals(approver)) {
            throw new ApiException(ErrorCode.SAME_REVIEWER_NOT_ALLOWED);
        }
        if (target.getStatus() != ReferenceStatus.DRAFT) {
            throw new ApiException(ErrorCode.REFERENCE_NOT_DRAFT);
        }
        boolean overlapsActive = sameType.stream()
                .filter(ReferenceValue::isActive)
                .anyMatch(active -> active.overlaps(target.getEffectiveFrom(), target.getEffectiveTo()));
        if (overlapsActive) {
            throw new ApiException(ErrorCode.REFERENCE_PERIOD_OVERLAP);
        }
        if (referenceValueRepository.activate(referenceId, approver, LocalDateTime.now(clock)) == 0) {
            throw new ApiException(ErrorCode.REFERENCE_NOT_DRAFT);
        }

        auditLogger.log(approver, AuditAction.REFERENCE_APPROVED, "REFERENCE_VALUE", referenceId.toString(),
                "refType=" + refType + ", year=" + target.getYear() + ", createdBy=" + target.getCreatedBy());
        eventPublisher.publishEvent(new ReferenceValueActivatedEvent(referenceId, refType, target.getYear()));
        return new ReferenceValueApproveResponse(referenceId, ReferenceStatus.ACTIVE, new ReJudgmentQueued(0, 0));
    }

    private static void requireEvidence(ReferenceValueCreateRequest request) {
        List<ApiException.FieldError> missing = new ArrayList<>();
        if (request.sourceUrl() == null || request.sourceUrl().isBlank()) {
            missing.add(required("sourceUrl", "출처 URL을 넣어 주세요"));
        }
        if (request.announcedAt() == null) {
            missing.add(required("announcedAt", "고시일을 넣어 주세요"));
        }
        if (request.effectiveFrom() == null) {
            missing.add(required("effectiveFrom", "적용 시작일을 넣어 주세요"));
        }
        if (request.effectiveTo() == null) {
            missing.add(required("effectiveTo", "적용 종료일을 넣어 주세요"));
        }
        if (!missing.isEmpty()) {
            throw new ApiException(ErrorCode.EVIDENCE_REQUIRED, missing);
        }
    }

    private static List<ReferenceValueRow> toRows(ReferenceType refType, List<RowRequest> requests) {
        boolean bracketed = refType == ReferenceType.KOSAF_BRACKET_BOUNDARY;
        Set<String> seen = new HashSet<>();
        List<ReferenceValueRow> rows = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            RowRequest row = requests.get(i);
            String field = "rows[" + i + "]";
            if (bracketed && row.bracket() == null) {
                throw ApiException.invalidField(field + ".bracket", FieldErrorReason.REQUIRED,
                        "학자금 지원구간 경곗값은 구간을 넣어 주세요");
            }
            if (!bracketed && row.bracket() != null) {
                throw ApiException.invalidField(field + ".bracket", FieldErrorReason.FORMAT,
                        "기준중위소득에는 구간을 넣지 않아요");
            }
            if (!seen.add(row.bracket() + ":" + row.householdSize())) {
                throw ApiException.invalidField(field + ".householdSize", FieldErrorReason.DUPLICATE,
                        "같은 가구원 수가 두 번 들어 있어요");
            }
            if (row.halfAmount() != null && (bracketed || Math.abs(row.halfAmount() * 2 - row.amount()) > 2)) {
                throw ApiException.invalidField(field + ".halfAmount", FieldErrorReason.RANGE,
                        "50% 금액은 기준중위소득 행에만, 기준액의 절반과 1원 안쪽으로 넣어 주세요");
            }
            rows.add(new ReferenceValueRow(row.householdSize(), row.bracket(), row.amount(), row.halfAmount()));
        }
        rows.sort(Comparator.comparing(ReferenceValueRow::bracket, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparingInt(ReferenceValueRow::householdSize));
        return rows;
    }

    private static boolean isWebUrl(String value) {
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            return uri.getHost() != null && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private static ApiException.FieldError required(String field, String message) {
        return new ApiException.FieldError(field, FieldErrorReason.REQUIRED, message);
    }
}
