package com.example.benefit.profile;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.segment.service.SegmentService;
import com.example.benefit.onboarding.AnswerChecker;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.onboarding.SensitiveAnswerGuard;
import com.example.benefit.onboarding.OnboardingStore.Header;
import com.example.benefit.profile.dto.ProfileResponse;
import com.example.benefit.profile.dto.ProfileUpdateRequest;
import com.example.benefit.profile.dto.ProfileUpdateResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 내 정보(프로필) 서비스 (PRF-01). 상황 입력 저장소({@link OnboardingStore})를 읽고 수정한다.
 * 세그먼트는 조회할 때마다 다시 분류하고(SEG-01), 판정 job id는 자리표시자다.
 */
@Service
public class ProfileService {

    private final OnboardingStore store;
    private final AnswerChecker answerChecker;
    private final SensitiveAnswerGuard sensitiveAnswerGuard;
    private final SegmentService segmentService;

    public ProfileService(OnboardingStore store, AnswerChecker answerChecker,
                          SensitiveAnswerGuard sensitiveAnswerGuard, SegmentService segmentService) {
        this.segmentService = segmentService;
        this.store = store;
        this.answerChecker = answerChecker;
        this.sensitiveAnswerGuard = sensitiveAnswerGuard;
    }

    /** API-018: 내 정보 조회. 저장된 단계 응답을 단계명 → (질문 key → 값)으로 돌려준다. */
    public ProfileResponse getProfile(Long memberId) {
        Header header = store.header(memberId);
        Segment segment = segmentService.primary(memberId);

        Map<String, Map<String, Object>> answers = new LinkedHashMap<>();
        store.allAnswers(memberId).forEach((step, values) -> answers.put(step.name(), values));

        return new ProfileResponse(
                memberId,
                segment,
                segment.label(),
                header.status(),
                answers,
                header.updatedAt());
    }

    /** API-019: 내 정보 수정. 전달된 단계만 통째로 교체 저장한다. */
    @Transactional
    public ProfileUpdateResponse updateProfile(Long memberId, ProfileUpdateRequest request) {
        // 없는 단계나 맞지 않는 답이 있거나 민감 항목이 하나라도 동의 없이 들어오면 아무 단계도 저장하지 않는다
        Map<OnboardingStep, Map<String, Object>> steps = new EnumMap<>(OnboardingStep.class);
        request.answers().forEach((stepName, values) -> steps.put(parseStep(stepName), values));
        steps.forEach(answerChecker::checkStep);
        steps.values().forEach(values -> sensitiveAnswerGuard.check(memberId, values));
        steps.forEach((step, values) -> store.saveStep(memberId, step, values));

        // TODO(ELG-01): 값 변경 후 판정 재요청. 현재는 자리표시자.
        String jobId = "elg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Segment segment = segmentService.primary(memberId);
        return new ProfileUpdateResponse(jobId, segment, segment.label());
    }

    private OnboardingStep parseStep(String stepName) {
        try {
            return OnboardingStep.valueOf(stepName);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "알 수 없는 상황 입력 단계예요: " + stepName);
        }
    }
}
