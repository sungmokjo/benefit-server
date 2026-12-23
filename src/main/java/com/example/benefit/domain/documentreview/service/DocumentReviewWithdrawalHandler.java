package com.example.benefit.domain.documentreview.service;

import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentWithdrawalHandler;
import com.example.benefit.domain.consent.service.WithdrawalEffect;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 서류 업로드 동의 철회 → 검토본 전부, 민감정보 동의 철회 → 건강 정보 서류 검토본을 즉시 파기한다.
 * 탈퇴하면 privacy의 MemberDataPurgeListener가 검토본을 지우므로, 여기서는 그 전에 검토 행만 잠근다.
 */
@Component
@RequiredArgsConstructor
class DocumentReviewWithdrawalHandler implements ConsentWithdrawalHandler {

    static final String ALL_REVIEWS = "documentReviews";
    static final String HEALTH_REVIEWS = "healthDocumentReviews";

    private final DocumentReviewRepository reviewRepository;

    @Override
    public boolean supports(ConsentType type) {
        return type == ConsentType.DOCUMENT_UPLOAD || type == ConsentType.SENSITIVE;
    }

    @Override
    public WithdrawalEffect onWithdrawn(Long memberId, ConsentType type) {
        reviewRepository.lockAllOfMember(memberId);
        if (type == ConsentType.DOCUMENT_UPLOAD) {
            return reviewRepository.deleteAllOfMember(memberId) > 0 ? new WithdrawalEffect(List.of(ALL_REVIEWS), 0) : WithdrawalEffect.NONE;
        }
        return reviewRepository.deleteHealthRelatedOfMember(memberId) > 0
                ? new WithdrawalEffect(List.of(HEALTH_REVIEWS), 0)
                : WithdrawalEffect.NONE;
    }

    @Order(Ordered.HIGHEST_PRECEDENCE)
    @EventListener
    public void onMemberWithdrawn(MemberWithdrawnEvent event) {
        reviewRepository.lockAllOfMember(event.memberId());
    }
}
