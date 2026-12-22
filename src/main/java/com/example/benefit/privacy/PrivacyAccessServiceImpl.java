package com.example.benefit.privacy;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.consent.service.ReJudgmentRequester;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.privacy.dto.PrivacyOverview;
import com.example.benefit.privacy.dto.ProfileItemDeleteResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * {@link PrivacyAccessService} 구현체. 상황 입력 응답은 {@link OnboardingStore}로 읽고 지운다.
 * uploadedDocuments는 보관 기간이 남은 서류 검토(DOC-02) 수다.
 * 항목을 실제로 지웠으면 판정(ELG-01)에 재판정을 요청한다. 지운 항목은 판정에서 '모름'으로 처리된다.
 */
@Service
@Transactional
public class PrivacyAccessServiceImpl implements PrivacyAccessService {

    static final String THIRD_PARTY_PROVISION = "없음";
    static final String REJUDGMENT_REASON = "PROFILE_ITEM_DELETED";
    static final String AI_PROCESSING_DETAIL =
            "정책 요약 생성에 외부 LLM을 쓰지만 개인 식별 정보와 정확한 금액은 보내지 않아요";
    private static final Pattern ITEM_KEY = Pattern.compile("^[A-Za-z][A-Za-z0-9]{0,63}$");

    private final MemberRepository memberRepository;
    private final OnboardingStore onboardingStore;
    private final ReJudgmentRequester reJudgmentRequester;
    private final PrivacyDocumentReviewReader documentReviewReader;

    public PrivacyAccessServiceImpl(MemberRepository memberRepository, OnboardingStore onboardingStore,
                                    ReJudgmentRequester reJudgmentRequester,
                                    PrivacyDocumentReviewReader documentReviewReader) {
        this.memberRepository = memberRepository;
        this.onboardingStore = onboardingStore;
        this.reJudgmentRequester = reJudgmentRequester;
        this.documentReviewReader = documentReviewReader;
    }

    @Override
    @Transactional(readOnly = true)
    public PrivacyOverview overview(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        Set<String> profileKeys = storedProfileKeys(memberId);

        List<PrivacyOverview.Item> items = new ArrayList<>();
        for (PrivacyItemCatalog.Item item : PrivacyItemCatalog.ITEMS) {
            items.add(view(item, isStored(item, member, profileKeys)));
        }
        for (String key : profileKeys) {
            if (PrivacyItemCatalog.find(key).isEmpty()) {
                items.add(view(PrivacyItemCatalog.fallback(key), true));
            }
        }
        return new PrivacyOverview(items, THIRD_PARTY_PROVISION,
                new PrivacyOverview.AiProcessing(true, AI_PROCESSING_DETAIL),
                (int) documentReviewReader.countByMemberIdAndExpiresAtAfter(memberId, KstTime.now().toLocalDateTime()));
    }

    @Override
    public ProfileItemDeleteResponse deleteItem(Long memberId, String itemKey) {
        if (itemKey == null || !ITEM_KEY.matcher(itemKey).matches()) {
            throw invalid("itemKey", "FORMAT", "항목 키 형식이 올바르지 않아요");
        }
        PrivacyItemCatalog.Item item = PrivacyItemCatalog.find(itemKey)
                .orElseGet(() -> PrivacyItemCatalog.fallback(itemKey));
        if (!item.deletable()) {
            throw invalid("itemKey", "REQUIRED", "필수 정보는 지울 수 없어요. 탈퇴로 처리해 주세요");
        }
        boolean removed = false;
        for (String key : item.keys()) {
            removed |= onboardingStore.removeAnswer(memberId, key);
        }
        if (!removed) {
            // 이미 없는 항목: 판정이 바뀔 게 없어 재판정하지 않는다(멱등)
            return new ProfileItemDeleteResponse(itemKey, null);
        }
        ProfileItemDeleteResponse.ReJudgment reJudgment = reJudgmentRequester.request(memberId, REJUDGMENT_REASON)
                .map(job -> new ProfileItemDeleteResponse.ReJudgment(job.status(), job.jobId()))
                .orElse(null);
        return new ProfileItemDeleteResponse(itemKey, reJudgment);
    }

    private Set<String> storedProfileKeys(Long memberId) {
        Set<String> keys = new LinkedHashSet<>();
        for (Map<String, Object> answers : onboardingStore.allAnswers(memberId).values()) {
            answers.forEach((key, value) -> {
                if (value != null) {
                    keys.add(key);
                }
            });
        }
        return keys;
    }

    private static boolean isStored(PrivacyItemCatalog.Item item, Member member, Set<String> profileKeys) {
        return switch (item.key()) {
            case "name" -> hasText(member.getName());
            case "email" -> hasText(member.getEmail());
            case "socialAccount" -> member.getProvider() != null;
            // 출생연월은 가입 때 회원 정보에도 저장된다
            case "birthYearMonth" -> hasText(member.getBirthYearMonth()) || profileKeys.contains(item.key());
            default -> item.keys().stream().anyMatch(profileKeys::contains);
        };
    }

    private static PrivacyOverview.Item view(PrivacyItemCatalog.Item item, boolean stored) {
        return new PrivacyOverview.Item(item.key(), item.label(), stored, item.purpose(),
                PrivacyItemCatalog.RETENTION_UNTIL_WITHDRAWAL, item.encrypted(), item.deletable());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** 필드 하나가 잘못된 400 INVALID_INPUT. */
    private static ApiException invalid(String field, String reason, String message) {
        return new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                List.of(new ApiException.FieldError(field, reason, message)));
    }
}
