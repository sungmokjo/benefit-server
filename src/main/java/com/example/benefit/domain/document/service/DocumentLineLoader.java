package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.entity.MemberDocumentCheck;
import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.document.repository.DocumentMasterRepository;
import com.example.benefit.domain.document.repository.MemberDocumentCheckRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentRepository;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 정책 서류에 서류 마스터, '내게 필요' 판단, 체크 상태를 붙인다.
 */
@Component
@RequiredArgsConstructor
class DocumentLineLoader {

    private final PolicyDocumentRepository policyDocumentRepository;
    private final DocumentMasterRepository documentMasterRepository;
    private final MemberDocumentCheckRepository checkRepository;
    private final MemberProfileReader memberProfileReader;
    private final ConditionRuleCodec conditionRuleCodec;

    List<DocumentLine> load(Collection<Long> policyIds, Long memberId) {
        if (policyIds.isEmpty()) {
            return List.of();
        }
        List<PolicyDocument> documents = policyDocumentRepository.findByPolicyIdInOrderByPolicyIdAscSortOrderAsc(policyIds);
        if (documents.isEmpty()) {
            return List.of();
        }
        Map<Long, DocumentMaster> masters = documentMasterRepository
                .findByIdIn(documents.stream().map(PolicyDocument::getDocumentId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(DocumentMaster::getId, Function.identity()));

        if (memberId == null) {
            return documents.stream()
                    .map(document -> new DocumentLine(document, masters.get(document.getDocumentId()), null, null))
                    .toList();
        }

        MemberProfile profile = memberProfileReader.read(memberId).orElse(null);
        Map<String, Boolean> checks = checkRepository.findByMemberIdAndPolicyIdIn(memberId, policyIds).stream()
                .collect(Collectors.toMap(
                        check -> key(check.getPolicyId(), check.getDocumentId()),
                        MemberDocumentCheck::isChecked));

        return documents.stream()
                .map(document -> new DocumentLine(
                        document,
                        masters.get(document.getDocumentId()),
                        myNeed(document, profile),
                        checks.getOrDefault(key(document.getPolicyId(), document.getDocumentId()), false)))
                .toList();
    }

    /**
     * 필수는 필요, 선택은 불필요. 조건부는 규칙을 프로필과 비교해 '해당 안 됨'이 확실할 때만 불필요로 본다
     * (규칙이 없거나 프로필 값을 모르면 놓치지 않도록 필요로 표시).
     */
    private boolean myNeed(PolicyDocument document, MemberProfile profile) {
        return switch (document.getRequirement()) {
            case REQUIRED -> true;
            case OPTIONAL -> false;
            case CONDITIONAL -> conditionRuleCodec.ruleOf(document)
                    .filter(rule -> profile != null)
                    .map(rule -> ConditionRuleEvaluator.evaluate(rule, profile.attributes()) != RuleOutcome.NO_MATCH)
                    .orElse(true);
        };
    }

    private static String key(Long policyId, Long documentId) {
        return policyId + ":" + documentId;
    }
}
