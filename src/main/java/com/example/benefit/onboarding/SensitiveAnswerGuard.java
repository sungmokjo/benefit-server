package com.example.benefit.onboarding;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.profile.service.ProfileAttributes;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 민감정보(장애·국가보훈·다문화·북한이탈·임신과 출산) 응답은 민감정보 처리 동의(SENSITIVE)가 있어야 저장한다.
 * 상황 입력(API-016)·내 정보 수정(API-019)이 저장 전에 부른다. 보완 질문(ONB-04)과 같은 규칙이다.
 * '모름'·'응답 안 함'에는 민감정보가 없으므로 동의 없이도 저장한다.
 */
@Component
public class SensitiveAnswerGuard {

    static final String MESSAGE =
            "민감정보 처리에 동의해야 이 항목을 저장할 수 있어요. 동의하지 않으려면 '응답 안 함'을 골라 주세요";
    /** 예전 문구에 동의한 회원은 이미 동의했다고 알고 있다 */
    static final String AGREE_AGAIN_MESSAGE =
            "민감정보 처리 동의에 이 항목이 새로 들어가서 다시 동의해야 저장할 수 있어요. 동의하지 않으려면 '응답 안 함'을 골라 주세요";

    private final FollowUpQuestionCatalog catalog;
    private final ConsentService consentService;
    private final MemberRepository memberRepository;

    public SensitiveAnswerGuard(FollowUpQuestionCatalog catalog, ConsentService consentService,
                                MemberRepository memberRepository) {
        this.catalog = catalog;
        this.consentService = consentService;
        this.memberRepository = memberRepository;
    }

    /**
     * 실제로 답한 민감 항목이 있는데 동의가 없으면 403 SENSITIVE_CONSENT_REQUIRED.
     * 답을 저장하는 트랜잭션에서 저장하기 전에 부른다. 확인하고 저장하는 사이에 동의를 철회하면 답이 남으므로 회원을 잠근다.
     */
    public void check(Long memberId, Map<String, Object> answers) {
        if (answers == null) {
            return;
        }
        ProfileAttributes attributes = new ProfileAttributes(answers);
        List<String> sensitive = answers.keySet().stream()
                .filter(key -> catalog.isSensitive(key) && attributes.value(key).isPresent())
                .toList();
        if (sensitive.isEmpty()) {
            return;
        }
        memberRepository.lock(memberId);
        List<String> disabled = consentService.disabledFields(memberId);
        List<String> refused = sensitive.stream().filter(disabled::contains).toList();
        if (!refused.isEmpty()) {
            String message = consentService.hasAgreed(memberId, ConsentType.SENSITIVE) ? AGREE_AGAIN_MESSAGE : MESSAGE;
            throw new ApiException(ErrorCode.SENSITIVE_CONSENT_REQUIRED, message,
                    refused.stream().map(key -> new ApiException.FieldError(key, "CONSENT", message)).toList());
        }
    }
}
