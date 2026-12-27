package com.example.benefit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.jwt.JwtProvider;
import com.example.benefit.domain.consent.dto.ConsentUpdateRequest;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.service.ConsentService;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.service.WithdrawalService;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.notification.NotificationSettingService;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest.Categories;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest.DeadlineAlerts;
import com.example.benefit.onboarding.OnboardingService;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.onboarding.dto.StepAnswersRequest;
import com.example.benefit.privacy.PrivacySuspensionService;
import com.example.benefit.privacy.SuspensionRequestStatus;
import com.example.benefit.privacy.dto.SuspensionRequestCreateRequest;
import com.example.benefit.privacy.dto.SuspensionRequestProcessRequest;
import com.example.benefit.privacy.export.ExportFormat;
import com.example.benefit.privacy.export.PrivacyExportService;
import com.example.benefit.privacy.export.dto.ExportCreateRequest;
import com.example.benefit.support.ApiTestSupport;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 같은 회원의 첫 저장이 겹쳐도 오류 없이 차례로 저장되는지 확인한다.
 * 두 요청이 다른 연결에서 겹쳐야 해서, 테스트 트랜잭션 없이 실제로 커밋하고 끝나면 지운다.
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OverlappingSaveTest extends ApiTestSupport {

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    OnboardingService onboardingService;

    @Autowired
    OnboardingStore onboardingStore;

    @Autowired
    ConsentService consentService;

    @Autowired
    FavoriteService favoriteService;

    @Autowired
    NotificationSettingService notificationSettingService;

    @Autowired
    PrivacySuspensionService suspensionService;

    @Autowired
    PrivacyExportService exportService;

    @Autowired
    WithdrawalService withdrawalService;

    @Autowired
    JwtProvider jwtProvider;

    private long memberId;

    @BeforeEach
    void signUp() {
        memberId = memberRepository.save(Member.socialSignup(SocialProvider.KAKAO, "overlap-" + System.nanoTime(),
                null, null, YearMonth.of(2003, 5), Instant.now())).getId();
    }

    @AfterEach
    void cleanUp() {
        // 저장 뒤에 다른 스레드에서 도는 작업(판정·내보내기 파일)이 끝난 다음에 지운다
        await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> {
            assertThat(count("eligibility_jobs")).isZero();
            assertThat(exportStatuses()).doesNotContain("PROCESSING");
        });
        for (String table : List.of("member_onboarding_answers", "member_onboardings", "member_followup_answers", "favorites",
                "notification_settings", "privacy_suspension_requests", "privacy_exports", "consents")) {
            jdbcClient.sql("DELETE FROM " + table + " WHERE member_id = :id").param("id", memberId).update();
        }
        jdbcClient.sql("DELETE FROM members WHERE id = :id").param("id", memberId).update();
    }

    @Test
    void 상황_입력의_서로_다른_단계가_겹쳐도_두_단계가_모두_남는다() throws Exception {
        overlap(() -> saveStep(OnboardingStep.BASIC, Map.of("gender", "FEMALE")),
                () -> saveStep(OnboardingStep.HOUSEHOLD, Map.of("householdSize", 1)));

        assertThat(onboardingStore.allAnswers(memberId)).isEqualTo(Map.of(
                OnboardingStep.BASIC, Map.of("gender", "FEMALE"),
                OnboardingStep.HOUSEHOLD, Map.of("householdSize", 1)));
        assertThat(count("member_onboardings")).isOne();
    }

    @Test
    void 상황_입력의_같은_단계가_겹치면_나중_답이_남는다() throws Exception {
        overlap(() -> saveStep(OnboardingStep.BASIC, Map.of("gender", "FEMALE")),
                () -> saveStep(OnboardingStep.BASIC, Map.of("gender", "MALE")));

        assertThat(onboardingStore.allAnswers(memberId))
                .isEqualTo(Map.of(OnboardingStep.BASIC, Map.of("gender", "MALE")));
    }

    @Test
    void 단계_저장과_완료가_겹쳐도_완료로_남는다() throws Exception {
        overlap(() -> saveStep(OnboardingStep.BASIC, Map.of("gender", "FEMALE")),
                () -> {
                    onboardingStore.complete(memberId);
                    return null;
                });

        assertThat(onboardingStore.header(memberId).status()).isEqualTo(OnboardingStatus.COMPLETED);
    }

    /** 한 단계의 답은 암호문 한 덩어리라, 겹쳐 고치면 먼저 쓴 답이 사라질 수 있다. */
    @Test
    void 같은_단계에_저장하는_보완_질문의_답이_겹쳐도_모두_남는다() throws Exception {
        overlap(() -> followUpService.answer(memberId, "flup_householdSize", new FollowUpAnswerRequest(2)),
                () -> followUpService.answer(memberId, "flup_householdType", new FollowUpAnswerRequest("GENERAL")));

        assertThat(onboardingStore.allAnswers(memberId)).isEqualTo(Map.of(
                OnboardingStep.HOUSEHOLD, Map.of("householdSize", 2, "householdType", "GENERAL")));
    }

    @Test
    void 같은_보완_질문에_겹쳐_답하면_나중_답이_남는다() throws Exception {
        overlap(() -> followUpService.answer(memberId, "flup_householdSize", new FollowUpAnswerRequest(2)),
                () -> followUpService.answer(memberId, "flup_householdSize", new FollowUpAnswerRequest(3)));

        assertThat(count("member_followup_answers")).isOne();
        assertThat(onboardingStore.allAnswers(memberId))
                .isEqualTo(Map.of(OnboardingStep.HOUSEHOLD, Map.of("householdSize", 3)));
    }

    @Test
    void 민감_답을_저장하는_동안_동의를_철회해도_그_답까지_지운다() throws Exception {
        agree(memberId, "TERMS", "PRIVACY_REQUIRED", "SENSITIVE");

        overlap(this::saveDisability, this::withdrawSensitiveConsent);

        assertThat(onboardingStore.allAnswers(memberId)).isEqualTo(Map.of(OnboardingStep.OTHER, Map.of()));
    }

    @Test
    void 동의를_철회하는_동안_온_민감_답은_저장하지_않는다() {
        agree(memberId, "TERMS", "PRIVACY_REQUIRED", "SENSITIVE");

        assertThatThrownBy(() -> overlap(this::withdrawSensitiveConsent, this::saveDisability))
                .cause().isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.SENSITIVE_CONSENT_REQUIRED));

        assertThat(onboardingStore.allAnswers(memberId)).isEmpty();
    }

    @Test
    void 같은_정책을_겹쳐_관심에_저장해도_하나만_남는다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        try {
            overlap(() -> favoriteService.save(memberId, policyId), () -> favoriteService.save(memberId, policyId));

            assertThat(favoriteService.policyIds(memberId)).containsExactly(policyId);
        } finally {
            jdbcClient.sql("DELETE FROM policies WHERE id = :id").param("id", policyId).update();
        }
    }

    @Test
    void 알림_설정이_겹치면_나중_설정이_남는다() throws Exception {
        overlap(() -> notificationSettingService.update(memberId, settings(NewPolicyDigest.DAILY)),
                () -> notificationSettingService.update(memberId, settings(NewPolicyDigest.WEEKLY)));

        assertThat(notificationSettingService.get(memberId).newPolicyDigest()).isEqualTo(NewPolicyDigest.WEEKLY);
    }

    @Test
    void 처리_정지_요청이_겹쳐도_하나만_접수한다() {
        SuspensionRequestCreateRequest request = new SuspensionRequestCreateRequest("맞춤 판정을 멈춰 주세요");

        assertThatThrownBy(() -> overlap(() -> suspensionService.create(memberId, request),
                () -> suspensionService.create(memberId, request)))
                .cause().isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.SUSPENSION_REQUEST_IN_PROGRESS));

        assertThat(suspensionService.myRequests(memberId)).hasSize(1);
    }

    /** 둘이 회원과 요청을 서로 반대 순서로 잠그면 서로 기다리다 한쪽이 오류로 끝난다. */
    @Test
    void 탈퇴하는_동안_운영자가_처리_정지를_완료해도_탈퇴가_끝난다() throws Exception {
        long requestId = suspensionService.create(memberId, new SuspensionRequestCreateRequest("맞춤 판정을 멈춰 주세요")).requestId();
        CompletableFuture<Object> completing = new CompletableFuture<>();

        transactionTemplate.executeWithoutResult(status -> {
            memberRepository.lock(memberId);
            completing.completeAsync(() -> suspensionService.process(requestId,
                    new SuspensionRequestProcessRequest(SuspensionRequestStatus.COMPLETED, "정지했어요"), "operator-overlap"));
            assertThatThrownBy(() -> completing.get(300, TimeUnit.MILLISECONDS))
                    .as("탈퇴가 끝날 때까지 기다린다").isInstanceOf(TimeoutException.class);
            withdrawalService.withdraw(memberId, jwtProvider.createReauthToken(memberId), null);
        });

        assertThat(memberRepository.existsById(memberId)).isFalse();
        assertThat(count("privacy_suspension_requests")).isZero();
        assertThatThrownBy(() -> completing.get(5, TimeUnit.SECONDS))
                .cause().isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void 같은_키의_내보내기_요청이_겹치면_먼저_만든_것을_돌려준다() throws Exception {
        ExportCreateRequest request = new ExportCreateRequest(ExportFormat.JSON);

        assertThat(overlap(() -> exportService.request(memberId, request, "same-key").exportId(),
                () -> exportService.request(memberId, request, "same-key").exportId())).isTrue();

        assertThat(count("privacy_exports")).isOne();
    }

    /**
     * 첫 요청이 저장했지만 아직 끝나지(커밋) 않았을 때 둘째 요청이 오게 한다. 둘째는 기다렸다가 이어서 처리돼야 한다.
     *
     * @return 두 요청의 결과가 같으면 true
     */
    private <T> boolean overlap(Supplier<T> first, Supplier<T> second) throws Exception {
        CompletableFuture<T> waiting = new CompletableFuture<>();
        T firstResult = transactionTemplate.execute(status -> {
            T result = first.get();
            waiting.completeAsync(second);
            assertThatThrownBy(() -> waiting.get(300, TimeUnit.MILLISECONDS))
                    .as("먼저 온 요청이 끝날 때까지 기다린다").isInstanceOf(TimeoutException.class);
            return result;
        });
        T secondResult = waiting.get(5, TimeUnit.SECONDS);
        return firstResult != null && firstResult.equals(secondResult);
    }

    private Object saveDisability() {
        return onboardingService.saveStep(memberId, OnboardingStep.OTHER, new StepAnswersRequest(Map.of("disability", "true")));
    }

    private Object withdrawSensitiveConsent() {
        return consentService.update(memberId, new ConsentUpdateRequest(List.of(
                new ConsentUpdateRequest.Item(ConsentType.SENSITIVE, LocalDate.of(2026, 12, 1), false))));
    }

    private Void saveStep(OnboardingStep step, Map<String, Object> answers) {
        onboardingStore.saveStep(memberId, step, answers);
        return null;
    }

    private static NotificationSettingsUpdateRequest settings(NewPolicyDigest digest) {
        return new NotificationSettingsUpdateRequest(new DeadlineAlerts(true, List.of(7)), true, digest,
                new Categories(false, false, false, false, false));
    }

    private long count(String table) {
        return jdbcClient.sql("SELECT COUNT(*) FROM " + table + " WHERE member_id = :id").param("id", memberId)
                .query(Long.class).single();
    }

    private List<String> exportStatuses() {
        return jdbcClient.sql("SELECT status FROM privacy_exports WHERE member_id = :id").param("id", memberId)
                .query(String.class).list();
    }
}
