package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.dto.MyDocumentsResponse;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.document.dto.MyDocumentsResponse.GroupDocument;
import com.example.benefit.domain.document.dto.MyDocumentsResponse.Item;
import com.example.benefit.domain.document.dto.MyDocumentsResponse.PolicyEntry;
import com.example.benefit.domain.document.dto.MyDocumentsResponse.PolicyGroup;
import com.example.benefit.domain.document.dto.MyDocumentsResponse.Warning;
import com.example.benefit.domain.document.dto.Readiness;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.document.repository.MemberDocumentCheckRepository;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyDocumentService {

    static final int DEADLINE_SOON_DAYS = 7;
    /** 정책을 지정하지 않았을 때 모으는 정책 수. 관심 정책은 담는 개수에 제한이 없어, 모두 읽으면 한 회원이 서버 메모리를 다 쓸 수 있다. */
    static final int MAX_DEFAULT_POLICIES = 200;
    static final String GOV_CHECK_NOTE = "행정정보 공동이용에 동의하면 담당 공무원이 확인해요";
    static final String AGENCY_CHECK_NOTE = "기관 확인 필요";

    private final PolicyRepository policyRepository;
    private final MemberDocumentCheckRepository checkRepository;
    private final DocumentLineLoader documentLineLoader;
    private final MemberPolicyListReader memberPolicyListReader;
    private final Clock clock;

    /**
     * @param requestedPolicyIds 없으면(null) 신청 진행 중인 정책, 관심 정책(API-044 명세), 서류를 체크한 정책 순으로 모은다.
     *                           이미 받는 중인 정책은 신청 서류가 필요 없어 넣지 않는다. 앞에서부터 {@value #MAX_DEFAULT_POLICIES}개까지만 본다
     */
    public MyDocumentsResponse getMyDocuments(Long memberId, List<Long> requestedPolicyIds) {
        List<Long> policyIds = requestedPolicyIds == null
                ? defaultPolicyIds(memberId)
                : requestedPolicyIds.stream().distinct().toList();

        Map<Long, Policy> policies = policyIds.isEmpty() ? Map.of()
                : policyRepository.findByIdIn(policyIds).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));
        List<Long> existingIds = policyIds.stream().filter(policies::containsKey).toList();

        List<DocumentLine> lines = documentLineLoader.load(existingIds, memberId).stream()
                .sorted(Comparator
                        .comparingInt((DocumentLine line) -> existingIds.indexOf(line.document().getPolicyId()))
                        .thenComparingInt(line -> line.document().getSortOrder()))
                .toList();

        Map<Long, List<DocumentLine>> byDocument = new LinkedHashMap<>();
        lines.forEach(line -> byDocument
                .computeIfAbsent(line.document().getDocumentId(), id -> new ArrayList<>())
                .add(line));

        List<Item> items = new ArrayList<>();
        List<Warning> warnings = new ArrayList<>();
        int counted = 0;
        int checked = 0;
        for (Map.Entry<Long, List<DocumentLine>> entry : byDocument.entrySet()) {
            List<DocumentLine> group = entry.getValue();
            DocumentLine first = group.getFirst();
            boolean allChecked = group.stream().allMatch(DocumentLine::isChecked);
            List<PolicyEntry> entries = group.stream()
                    .map(line -> toEntry(line, policies.get(line.document().getPolicyId())))
                    .toList();
            items.add(new Item(entry.getKey(), first.name(), entries, allChecked, first.issuer(), first.issueUrl()));

            ValidityPeriods.differenceWarning(group.stream().map(line -> line.document().getValidityText()).toList())
                    .ifPresent(message -> warnings.add(new Warning(entry.getKey(), message)));

            if (group.stream().anyMatch(DocumentLine::countsForReadiness)) {
                counted++;
                if (allChecked) {
                    checked++;
                }
            }
        }
        return new MyDocumentsResponse(groups(existingIds, policies, lines), items, warnings, Readiness.of(checked, counted));
    }

    private List<Long> defaultPolicyIds(Long memberId) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        memberPolicyListReader.trackedPolicies(memberId).stream()
                .filter(policy -> policy.origin() == PolicyOrigin.APPLYING)
                .map(TrackedPolicy::policyId)
                .forEach(ids::add);
        ids.addAll(memberPolicyListReader.favoritePolicyIds(memberId));
        ids.addAll(checkRepository.findPolicyIdsByMemberId(memberId));
        return ids.stream().limit(MAX_DEFAULT_POLICIES).toList();
    }

    /** 정책별 묶음: 정책 순서대로, 서류가 등록된 정책만. */
    private List<PolicyGroup> groups(List<Long> policyIds, Map<Long, Policy> policies, List<DocumentLine> lines) {
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, List<DocumentLine>> byPolicy = lines.stream()
                .collect(Collectors.groupingBy(line -> line.document().getPolicyId(), LinkedHashMap::new, Collectors.toList()));
        return policyIds.stream()
                .filter(byPolicy::containsKey)
                .map(policyId -> toGroup(policies.get(policyId), byPolicy.get(policyId), now))
                .toList();
    }

    private static PolicyGroup toGroup(Policy policy, List<DocumentLine> lines, LocalDateTime now) {
        LocalDateTime end = policy.isApplyAlwaysOpen() ? null : ApplyEnd.effective(policy.getApplyEndAt());
        long days = end == null ? -1 : ChronoUnit.DAYS.between(now.toLocalDate(), end.toLocalDate());
        Long daysLeft = days < 0 ? null : days;
        int counted = (int) lines.stream().filter(DocumentLine::countsForReadiness).count();
        int checked = (int) lines.stream().filter(line -> line.countsForReadiness() && line.isChecked()).count();
        List<GroupDocument> documents = lines.stream()
                .map(line -> {
                    PolicyDocument document = line.document();
                    return new GroupDocument(document.getDocumentId(), line.name(), document.getRequirement(),
                            requirementLabel(document.getRequirement()), line.myNeed(), document.isGovCheck(),
                            document.getValidityText(), description(document), line.issuer(), line.issueUrl(), line.isChecked());
                })
                .toList();
        return new PolicyGroup(policy.getId(), policy.getName(), KoreanTime.toOffset(end), daysLeft,
                daysLeft != null && daysLeft <= DEADLINE_SOON_DAYS, Readiness.of(checked, counted), documents);
    }

    static String requirementLabel(DocumentRequirement requirement) {
        return switch (requirement) {
            case REQUIRED -> "필수";
            case OPTIONAL -> "선택";
            case CONDITIONAL -> "조건부";
        };
    }

    /** "주민등록상 세대주가 아니면 · 발급일로부터 3개월 이내 · 기관 확인 필요" */
    static String description(PolicyDocument document) {
        List<String> parts = new ArrayList<>();
        if (document.getRequirement() == DocumentRequirement.CONDITIONAL && hasText(document.getConditionText())) {
            parts.add(document.getConditionText().strip());
        }
        if (hasText(document.getValidityText())) {
            parts.add(document.getValidityText().strip());
        }
        if (document.isGovCheck()) {
            parts.add(GOV_CHECK_NOTE);
        }
        if (document.isNeedsAgencyCheck()) {
            parts.add(AGENCY_CHECK_NOTE);
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static PolicyEntry toEntry(DocumentLine line, Policy policy) {
        PolicyDocument document = line.document();
        return new PolicyEntry(
                document.getPolicyId(),
                policy.getName(),
                document.getRequirement(),
                line.myNeed(),
                document.isGovCheck(),
                document.getValidityText(),
                line.isChecked());
    }
}
