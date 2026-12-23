package com.example.benefit.domain.applicationguide.service;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.applicationguide.dto.ApplicationStepsRequest.StepRequest;
import com.example.benefit.domain.applicationguide.dto.ApplicationStepsRequest;
import com.example.benefit.domain.applicationguide.dto.ApplicationStepsResponse;
import com.example.benefit.domain.applicationguide.dto.ApplicationStepsSaveResponse;
import com.example.benefit.domain.applicationguide.entity.AfterApplyStep;
import com.example.benefit.domain.applicationguide.entity.ApplicationGuide;
import com.example.benefit.domain.applicationguide.entity.ApplicationStep;
import com.example.benefit.domain.applicationguide.repository.ApplicationGuideRepository;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ApplicationStepAdminService {

    private final PolicyRepository policyRepository;
    private final ApplicationGuideRepository guideRepository;
    private final AuditLogger auditLogger;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ApplicationStepsResponse getSteps(Long policyId) {
        policyRepository.verifyExists(policyId);
        ApplicationGuide guide = guideRepository.findByPolicyId(policyId)
                .orElseGet(() -> ApplicationGuide.forPolicy(policyId));

        List<ApplicationStep> saved = guide.getSteps();
        List<ApplicationStepsResponse.Step> steps = IntStream.range(0, saved.size())
                .mapToObj(i -> new ApplicationStepsResponse.Step(i + 1, saved.get(i).content(), saved.get(i).sourceUrl()))
                .toList();
        return new ApplicationStepsResponse(policyId, steps,
                guide.getAfterApplySteps().stream().map(AfterApplyStep::content).toList(),
                guide.isStepsVerified(), KoreanTime.toOffset(guide.getStepsUpdatedAt()));
    }

    @Transactional
    public ApplicationStepsSaveResponse saveSteps(Long policyId, ApplicationStepsRequest request, String operator) {
        policyRepository.verifyExists(policyId);
        List<StepRequest> ordered = validateAndOrder(request);

        List<ApplicationStep> steps = ordered.stream()
                .map(step -> new ApplicationStep(step.text().strip(), step.sourceUrl().strip()))
                .toList();
        List<AfterApplyStep> afterApply = request.afterApply() == null ? List.of()
                : request.afterApply().stream().map(text -> new AfterApplyStep(text.strip())).toList();

        ApplicationGuide guide = guideRepository.findByPolicyId(policyId)
                .orElseGet(() -> ApplicationGuide.forPolicy(policyId));
        guide.replaceSteps(steps, afterApply, request.verified(), LocalDateTime.now(clock));
        guideRepository.save(guide);
        auditLogger.log(operator, AuditAction.APPLICATION_STEPS_SAVED, "POLICY", policyId.toString(),
                "steps=" + steps.size() + ", verified=" + guide.isStepsVerified());

        return new ApplicationStepsSaveResponse(policyId, steps.size(), guide.isStepsVerified());
    }

    private static List<StepRequest> validateAndOrder(ApplicationStepsRequest request) {
        List<StepRequest> steps = request.steps();
        if (request.verified() && steps.isEmpty()) {
            throw ApiException.invalidField("steps", FieldErrorReason.REQUIRED, "게시하려면 단계를 하나 이상 넣어 주세요");
        }

        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < steps.size(); i++) {
            if (!seen.add(steps.get(i).no())) {
                throw ApiException.invalidField("steps[" + i + "].no", FieldErrorReason.DUPLICATE, "단계 번호가 겹쳐요");
            }
        }

        List<ApiException.FieldError> missingEvidence = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            String sourceUrl = steps.get(i).sourceUrl();
            if (sourceUrl == null || sourceUrl.isBlank()) {
                missingEvidence.add(new ApiException.FieldError("steps[" + i + "].sourceUrl", FieldErrorReason.REQUIRED,
                        "단계 출처를 넣어 주세요"));
            }
        }
        if (!missingEvidence.isEmpty()) {
            throw new ApiException(ErrorCode.EVIDENCE_REQUIRED, missingEvidence);
        }

        for (int i = 0; i < steps.size(); i++) {
            if (OfficialSiteDomainPolicy.httpHostOf(steps.get(i).sourceUrl()) == null) {
                throw ApiException.invalidField("steps[" + i + "].sourceUrl", FieldErrorReason.FORMAT,
                        "출처 URL은 http 또는 https 주소로 넣어 주세요");
            }
        }

        return steps.stream().sorted(Comparator.comparing(StepRequest::no)).toList();
    }
}
