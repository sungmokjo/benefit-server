package com.example.benefit.domain.document.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.domain.document.dto.DocumentMastersResponse;
import com.example.benefit.domain.document.dto.PolicyDocumentsRequest.ConditionRuleRequest;
import com.example.benefit.domain.document.dto.PolicyDocumentsRequest.DocumentRequest;
import com.example.benefit.domain.document.dto.PolicyDocumentsRequest;
import com.example.benefit.domain.document.dto.PolicyDocumentsResponse;
import com.example.benefit.domain.document.dto.PolicyDocumentsSaveResponse;
import com.example.benefit.domain.document.entity.ConditionOperator;
import com.example.benefit.domain.document.entity.DocumentMaster;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.document.repository.DocumentMasterRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PolicyDocumentAdminService {

    private final PolicyRepository policyRepository;
    private final ConditionFields conditionFields;
    private final PolicyDocumentRepository policyDocumentRepository;
    private final DocumentMasterRepository documentMasterRepository;
    private final ConditionRuleCodec conditionRuleCodec;

    @Transactional(readOnly = true)
    public DocumentMastersResponse getDocumentMasters() {
        return new DocumentMastersResponse(documentMasterRepository.findAllByOrderByIdAsc().stream()
                .map(master -> new DocumentMastersResponse.Item(master.getId(), master.getName(), master.getIssuer(),
                        master.getIssueUrl()))
                .toList());
    }

    @Transactional(readOnly = true)
    public PolicyDocumentsResponse getDocuments(Long policyId) {
        policyRepository.verifyExists(policyId);
        List<PolicyDocument> documents = policyDocumentRepository.findByPolicyIdOrderBySortOrderAsc(policyId);
        Map<Long, String> names = documentMasterRepository
                .findByIdIn(documents.stream().map(PolicyDocument::getDocumentId).toList()).stream()
                .collect(Collectors.toMap(DocumentMaster::getId, DocumentMaster::getName));
        return new PolicyDocumentsResponse(policyId, documents.stream()
                .map(document -> toItem(document, names.get(document.getDocumentId())))
                .toList());
    }

    private PolicyDocumentsResponse.Item toItem(PolicyDocument document, String name) {
        PolicyDocumentsResponse.Rule rule = conditionRuleCodec.ruleOf(document)
                .map(saved -> new PolicyDocumentsResponse.Rule(saved.field(), saved.operator(), saved.value()))
                .orElse(null);
        return new PolicyDocumentsResponse.Item(document.getDocumentId(), name, document.getRequirement(),
                document.getConditionText(), rule, document.isGovCheck(), document.getValidityText(),
                document.getSourceText(), document.isNeedsAgencyCheck());
    }

    @Transactional
    public PolicyDocumentsSaveResponse replaceDocuments(Long policyId, PolicyDocumentsRequest request) {
        policyRepository.verifyExists(policyId);
        List<DocumentRequest> documents = request.documents();
        validate(documents);
        verifyMastersExist(documents);

        List<PolicyDocument> entities = new ArrayList<>();
        for (int i = 0; i < documents.size(); i++) {
            DocumentRequest document = documents.get(i);
            ConditionRuleRequest rule = document.conditionRule();
            entities.add(PolicyDocument.create(
                    policyId,
                    document.documentId(),
                    document.requirement(),
                    blankToNull(document.conditionText()),
                    rule == null ? null : rule.field().strip(),
                    rule == null ? null : rule.operator(),
                    rule == null ? null : conditionRuleCodec.encodeValue(rule.value()),
                    document.govCheck(),
                    Boolean.TRUE.equals(document.needsAgencyCheck()),
                    blankToNull(document.validityText()),
                    document.sourceText().strip(),
                    i));
        }

        policyDocumentRepository.deleteByPolicyId(policyId);
        policyDocumentRepository.saveAll(entities);
        return new PolicyDocumentsSaveResponse(policyId, entities.size());
    }

    private void validate(List<DocumentRequest> documents) {
        Set<String> conditionNames = conditionFields.names();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < documents.size(); i++) {
            DocumentRequest document = documents.get(i);
            String path = "documents[" + i + "]";
            if (!seen.add(document.documentId())) {
                throw ApiException.invalidField(path + ".documentId", FieldErrorReason.DUPLICATE, "같은 서류가 두 번 들어 있어요");
            }
            ConditionRuleRequest rule = document.conditionRule();
            if (rule == null) {
                continue;
            }
            if (document.requirement() != DocumentRequirement.CONDITIONAL) {
                throw ApiException.invalidField(path + ".conditionRule", FieldErrorReason.FORMAT,
                        "조건 규칙은 조건부 서류에만 넣을 수 있어요");
            }
            if (!conditionNames.contains(rule.field().strip())) {
                throw ApiException.invalidField(path + ".conditionRule.field", FieldErrorReason.FORMAT,
                        "없는 항목 이름이에요. 쓸 수 있는 이름: " + String.join(", ", conditionNames));
            }
            if (!isValueValidFor(rule.operator(), rule.value())) {
                throw ApiException.invalidField(path + ".conditionRule.value", FieldErrorReason.FORMAT,
                        "연산자에 맞는 값을 넣어 주세요");
            }
        }
    }

    private static boolean isValueValidFor(ConditionOperator operator, Object value) {
        if (operator.isMembership()) {
            return value instanceof Collection<?> values && !values.isEmpty();
        }
        if (operator.isNumericComparison()) {
            return value instanceof Number;
        }
        return value != null && !(value instanceof Collection<?>) && !(value instanceof Map<?, ?>);
    }

    private void verifyMastersExist(List<DocumentRequest> documents) {
        List<Long> ids = documents.stream().map(DocumentRequest::documentId).toList();
        if (ids.isEmpty()) {
            return;
        }
        Set<Long> found = documentMasterRepository.findByIdIn(ids).stream()
                .map(DocumentMaster::getId)
                .collect(Collectors.toSet());
        List<ApiException.FieldError> missing = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            if (!found.contains(ids.get(i))) {
                missing.add(new ApiException.FieldError("documents[" + i + "].documentId", "NOT_FOUND", "없는 서류예요"));
            }
        }
        if (!missing.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, missing);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
