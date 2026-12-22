package com.example.benefit.domain.document.service;

import com.example.benefit.domain.document.dto.DocumentCheckResponse;
import com.example.benefit.domain.document.dto.PolicyDocumentChecklistResponse;
import com.example.benefit.domain.document.dto.Readiness;
import com.example.benefit.domain.document.entity.MemberDocumentCheck;
import com.example.benefit.domain.document.entity.PolicyDocument;
import com.example.benefit.domain.document.repository.MemberDocumentCheckRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PolicyDocumentService {

    static final String NOTICE_AGENCY_CHECK = "기관 확인 필요";

    private final PolicyRepository policyRepository;
    private final PolicyDocumentRepository policyDocumentRepository;
    private final MemberDocumentCheckRepository checkRepository;
    private final DocumentLineLoader documentLineLoader;
    private final Clock clock;

    public PolicyDocumentChecklistResponse getChecklist(Long policyId, Long memberId) {
        policyRepository.verifyExists(policyId);
        List<DocumentLine> lines = documentLineLoader.load(List.of(policyId), memberId);
        List<PolicyDocumentChecklistResponse.Item> items = lines.stream()
                .map(PolicyDocumentService::toItem)
                .toList();
        return new PolicyDocumentChecklistResponse(policyId, items, memberId == null ? null : readinessOf(lines));
    }

    /**
     * 같은 요청을 반복해도 결과가 같다(PUT). 동시에 처음 저장하는 경우는 유니크 키 충돌 후 갱신으로 처리한다.
     * 트랜잭션 밖에서 돌아, 충돌한 저장만 롤백되고 이어서 갱신한다.
     */
    public DocumentCheckResponse saveCheck(Long memberId, Long policyId, Long documentId, boolean checked) {
        policyDocumentRepository.findByPolicyIdAndDocumentId(policyId, documentId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));

        LocalDateTime now = LocalDateTime.now(clock);
        if (checkRepository.updateChecked(memberId, policyId, documentId, checked, now) == 0) {
            try {
                checkRepository.save(MemberDocumentCheck.create(memberId, policyId, documentId, checked, now));
            } catch (DataIntegrityViolationException e) {
                checkRepository.updateChecked(memberId, policyId, documentId, checked, now);
            }
        }

        List<DocumentLine> lines = documentLineLoader.load(List.of(policyId), memberId);
        return new DocumentCheckResponse(policyId, documentId, checked, readinessOf(lines));
    }

    static Readiness readinessOf(List<DocumentLine> lines) {
        List<DocumentLine> counted = lines.stream().filter(DocumentLine::countsForReadiness).toList();
        int checked = (int) counted.stream().filter(DocumentLine::isChecked).count();
        return Readiness.of(checked, counted.size());
    }

    private static PolicyDocumentChecklistResponse.Item toItem(DocumentLine line) {
        PolicyDocument document = line.document();
        return new PolicyDocumentChecklistResponse.Item(
                document.getDocumentId(),
                line.name(),
                document.getRequirement(),
                document.getConditionText(),
                line.myNeed(),
                document.isGovCheck(),
                line.issuer(),
                line.issueUrl(),
                document.getValidityText(),
                document.getSourceText(),
                line.checked(),
                document.isNeedsAgencyCheck() ? NOTICE_AGENCY_CHECK : null);
    }
}
