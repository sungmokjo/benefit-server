package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.dto.MyDocumentsResponse;
import com.example.benefit.domain.document.dto.MyDocumentsResponse.Item;
import com.example.benefit.domain.document.dto.MyDocumentsResponse.PolicyEntry;
import com.example.benefit.domain.document.dto.MyDocumentsResponse.Warning;
import com.example.benefit.domain.document.dto.Readiness;
import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.document.repository.MemberDocumentCheckRepository;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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

    private final PolicyRepository policyRepository;
    private final MemberDocumentCheckRepository checkRepository;
    private final DocumentLineLoader documentLineLoader;

    /**
     * @param requestedPolicyIds 없으면(null) 회원이 서류를 챙기고 있는 정책 전체
     */
    public MyDocumentsResponse getMyDocuments(Long memberId, List<Long> requestedPolicyIds) {
        List<Long> policyIds = requestedPolicyIds == null
                ? checkRepository.findPolicyIdsByMemberId(memberId)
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
        return new MyDocumentsResponse(items, warnings, Readiness.of(checked, counted));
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
