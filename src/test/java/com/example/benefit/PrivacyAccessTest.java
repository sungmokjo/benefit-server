package com.example.benefit;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.documentreview.entity.DocumentReview;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.privacy.PrivacyAccessService;
import com.example.benefit.privacy.dto.PrivacyOverview;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 개인정보 열람(API-022)·항목 삭제(API-025)와 탈퇴 시 상황 입력 삭제.
 */
@SpringBootTest
@Transactional
class PrivacyAccessTest {

    @Autowired PrivacyAccessService privacyAccessService;
    @Autowired MemberRepository memberRepository;
    @Autowired OnboardingStore onboardingStore;
    @Autowired DocumentReviewRepository documentReviewRepository;
    @Autowired ApplicationEventPublisher eventPublisher;

    Long memberId;

    @BeforeEach
    void setUp() {
        memberId = memberRepository.save(Member.socialSignup(SocialProvider.KAKAO, "kakao-1", null, "다원",
                YearMonth.of(2004, 3), Instant.now())).getId();
        Map<String, Object> basic = new LinkedHashMap<>();
        basic.put("birthYearMonth", "2004-03");
        basic.put("regionCode", "11440");
        basic.put("gender", "FEMALE");
        onboardingStore.saveStep(memberId, OnboardingStep.BASIC, basic);
        onboardingStore.saveStep(memberId, OnboardingStep.ECONOMY, Map.of("householdMonthlyIncome", 3_000_000));
        onboardingStore.saveStep(memberId, OnboardingStep.OTHER, Map.of("petCount", 2));
    }

    @Test
    void overview_lists_catalog_and_extra_stored_items() {
        PrivacyOverview overview = privacyAccessService.overview(memberId);

        assertThat(overview.items()).extracting(PrivacyOverview.Item::itemKey)
                .startsWith("name", "email", "socialAccount", "birthYearMonth", "sigunguCode", "gender")
                .contains("householdSize", "householdMonthlyIncome", "kosafBracket", "childCount")
                .doesNotContain("regionCode", "sidoCode")
                .endsWith("petCount");
        // 지금 온보딩 질문 키(regionCode)로 저장돼도 명세 키(sigunguCode) 항목 하나로 보인다
        assertThat(item(overview, "sigunguCode").label()).isEqualTo("거주 지역");
        assertThat(item(overview, "sigunguCode").stored()).isTrue();
        assertThat(item(overview, "sigunguCode").deletable()).isFalse();
        assertThat(item(overview, "householdMonthlyIncome").label()).isEqualTo("가구 월평균 소득");
        assertThat(item(overview, "householdMonthlyIncome").deletable()).isTrue();
        assertThat(item(overview, "householdSize").stored()).isFalse();
        assertThat(item(overview, "petCount").label()).isEqualTo("petCount");
        assertThat(item(overview, "petCount").stored()).isTrue();
        assertThat(item(overview, "name").stored()).isTrue();
        assertThat(item(overview, "email").stored()).isFalse();
        assertThat(item(overview, "email").deletable()).isFalse();
        assertThat(item(overview, "birthYearMonth").deletable()).isFalse();
        assertThat(item(overview, "gender").encrypted()).isTrue();
        assertThat(item(overview, "gender").deletable()).isTrue();
        assertThat(item(overview, "householdMonthlyIncome").stored()).isTrue();
        assertThat(overview.thirdPartyProvision()).isEqualTo("없음");
        assertThat(overview.aiProcessing().entrusted()).isTrue();
        assertThat(overview.uploadedDocuments()).isZero();
    }

    @Test
    void uploaded_documents_count_only_kept_reviews() {
        LocalDateTime now = KstTime.now().toLocalDateTime();
        documentReviewRepository.save(DocumentReview.submit(memberId, 1L, null, 30, now));
        documentReviewRepository.save(DocumentReview.submit(memberId, 2L, null, 30, now.minusDays(31)));
        documentReviewRepository.save(DocumentReview.submit(memberId + 1, 1L, null, 30, now));

        assertThat(privacyAccessService.overview(memberId).uploadedDocuments()).isEqualTo(1);
    }

    @Test
    void delete_optional_item_is_idempotent_and_keeps_others() {
        var first = privacyAccessService.deleteItem(memberId, "gender");
        var again = privacyAccessService.deleteItem(memberId, "gender");

        assertThat(first.deletedItem()).isEqualTo("gender");
        // 실제로 지웠으면 판정 작업이 생긴다(테스트는 커밋되지 않아 대기 상태로 남는다)
        assertThat(first.reJudgment()).isNotNull();
        assertThat(first.reJudgment().jobId()).startsWith("jdg_");
        assertThat(first.reJudgment().status()).isEqualTo("QUEUED");
        // 이미 없는 항목은 재판정하지 않는다
        assertThat(again.deletedItem()).isEqualTo("gender");
        assertThat(again.reJudgment()).isNull();
        Map<String, Object> basic = onboardingStore.allAnswers(memberId).get(OnboardingStep.BASIC);
        assertThat(basic).doesNotContainKey("gender").containsEntry("regionCode", "11440");
        assertThat(item(privacyAccessService.overview(memberId), "gender").stored()).isFalse();
        assertThat(onboardingStore.answeredSteps(memberId)).contains(OnboardingStep.BASIC);

        privacyAccessService.deleteItem(memberId, "householdMonthlyIncome");
        assertThat(item(privacyAccessService.overview(memberId), "householdMonthlyIncome").stored()).isFalse();
    }

    @Test
    void required_account_and_bad_keys_are_rejected() {
        for (String key : new String[]{"birthYearMonth", "regionCode", "sigunguCode", "email", "socialAccount", "bad-key!"}) {
            assertThatThrownBy(() -> privacyAccessService.deleteItem(memberId, key))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
        }
        assertThat(onboardingStore.allAnswers(memberId).get(OnboardingStep.BASIC)).containsKey("birthYearMonth");
    }

    @Test
    void withdrawal_deletes_onboarding_answers() {
        eventPublisher.publishEvent(new MemberWithdrawnEvent(memberId));

        assertThat(onboardingStore.allAnswers(memberId)).isEmpty();
        assertThat(onboardingStore.answeredSteps(memberId)).isEmpty();
    }

    private static PrivacyOverview.Item item(PrivacyOverview overview, String key) {
        return overview.items().stream().filter(i -> i.itemKey().equals(key)).findFirst().orElseThrow();
    }
}
