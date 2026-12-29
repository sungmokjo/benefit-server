package com.example.benefit.onboarding;

import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentWithdrawalHandler;
import com.example.benefit.domain.consent.service.WithdrawalEffect;
import com.example.benefit.domain.profile.service.ProfileAttributes;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import com.example.benefit.followup.MemberFollowUpAnswerRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 민감정보 동의 철회 → 상황 입력에 저장한 민감 항목(장애·국가보훈·다문화·북한이탈·임신과 출산)의 답을 즉시 파기한다.
 * '모름'·'응답 안 함'에는 민감정보가 없으므로 둔다({@link SensitiveAnswerGuard}와 같은 기준).
 * 이 답으로 만든 판정 근거는 철회에 이어지는 재판정이 지운다.
 */
@Component
class SensitiveAnswerWithdrawalHandler implements ConsentWithdrawalHandler {

    private final OnboardingStore store;
    private final FollowUpQuestionCatalog catalog;
    private final MemberFollowUpAnswerRepository followUpAnswerRepository;

    SensitiveAnswerWithdrawalHandler(OnboardingStore store, FollowUpQuestionCatalog catalog,
                                     MemberFollowUpAnswerRepository followUpAnswerRepository) {
        this.store = store;
        this.catalog = catalog;
        this.followUpAnswerRepository = followUpAnswerRepository;
    }

    @Override
    public boolean supports(ConsentType type) {
        return type == ConsentType.SENSITIVE;
    }

    @Override
    public WithdrawalEffect onWithdrawn(Long memberId, ConsentType type) {
        Set<String> purged = new LinkedHashSet<>();
        store.allAnswers(memberId).values().forEach(answers -> answers.forEach((key, value) -> {
            if (catalog.isSensitive(key) && !ProfileAttributes.isUnanswered(value)) {
                purged.add(key);
            }
        }));
        if (purged.isEmpty()) {
            return WithdrawalEffect.NONE;
        }
        purged.forEach(key -> store.removeAnswer(memberId, key));
        // 보완 질문은 답한 항목을 30일 동안 다시 묻지 않는다. 답이 없어졌으니 다시 동의하면 바로 물을 수 있게 기록도 지운다
        followUpAnswerRepository.deleteByMemberIdAndFieldIn(memberId, purged);
        return new WithdrawalEffect(List.copyOf(purged), 0);
    }
}
