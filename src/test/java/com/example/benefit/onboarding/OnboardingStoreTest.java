package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 공유 저장소 {@link OnboardingStore} 검증 (설계 5.4): 암호화 저장·상태전이·조립.
 */
@SpringBootTest
@Transactional
class OnboardingStoreTest {

    @Autowired
    private OnboardingStore store;

    @Autowired
    private MemberOnboardingRepository onboardingRepo;

    @Autowired
    private MemberOnboardingAnswerRepository answerRepo;

    @Autowired
    private OnboardingAnswersCodec codec;

    @Autowired
    private MemberRepository memberRepository;

    @Test
    void save_step_persists_encrypted_and_marks_in_progress() {
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "11110", "income", "UNKNOWN"));

        assertThat(store.header(10L).status()).isEqualTo(OnboardingStatus.IN_PROGRESS);
        assertThat(store.answeredSteps(10L)).containsExactly(OnboardingStep.BASIC);
        assertThat(store.allAnswers(10L).get(OnboardingStep.BASIC)).containsEntry("regionCode", "11110");
        // 저장 컬럼은 평문이 아니다
        assertThat(answerRepo.findByMemberIdAndStep(10L, OnboardingStep.BASIC).orElseThrow().getAnswersEnc())
                .doesNotContain("11110");
    }

    @Test
    void save_step_replaces_same_step_without_duplicate_rows() {
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "11110"));
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "48170"));

        assertThat(answerRepo.findByMemberId(10L)).hasSize(1);
        assertThat(store.allAnswers(10L).get(OnboardingStep.BASIC)).containsEntry("regionCode", "48170");
    }

    @Test
    void empty_answers_still_counts_as_answered() {
        store.saveStep(10L, OnboardingStep.HOUSEHOLD, Map.of());

        assertThat(store.answeredSteps(10L)).contains(OnboardingStep.HOUSEHOLD);
    }

    @Test
    void complete_is_idempotent_and_keeps_first_completed_at() {
        store.saveStep(10L, OnboardingStep.BASIC, Map.of("regionCode", "11110"));
        store.complete(10L);
        OffsetDateTime first = onboardingRepo.findById(10L).orElseThrow().getCompletedAt();

        store.complete(10L);

        assertThat(first).isNotNull();
        assertThat(onboardingRepo.findById(10L).orElseThrow().getCompletedAt()).isEqualTo(first);
        assertThat(store.header(10L).status()).isEqualTo(OnboardingStatus.COMPLETED);
    }

    /** 임신·출산은 곧 달라지는 건강 정보다. 여섯 달이 지난 답으로 계속 판정하지 않게 지우고 다시 묻는다. */
    @Test
    void 임신과_출산_답은_여섯_달이_지나면_지운다() {
        on("2026-12-29").saveStep(10L, OnboardingStep.OTHER, Map.of("pregnancyStatus", "NONE", "childCount", 1));
        assertThat(store.allAnswers(10L).get(OnboardingStep.OTHER)).as("답한 날은 답이 아니라 내주지 않는다")
                .isEqualTo(Map.of("pregnancyStatus", "NONE", "childCount", 1));

        on("2027-06-28").removeExpired(10L);
        assertThat(store.allAnswers(10L).get(OnboardingStep.OTHER)).containsKey("pregnancyStatus");

        on("2027-06-29").removeExpired(10L);
        assertThat(store.allAnswers(10L).get(OnboardingStep.OTHER)).isEqualTo(Map.of("childCount", 1));
    }

    /** 내 정보 화면은 단계를 통째로 보낸다. 자녀 수만 고친 것을 임신·출산에 새로 답한 것으로 보지 않는다. */
    @Test
    void 다른_답을_고쳐도_임신과_출산에_답한_날은_그대로다() {
        on("2026-12-29").saveStep(10L, OnboardingStep.OTHER, Map.of("pregnancyStatus", "NONE", "childCount", 1));
        on("2027-05-01").saveStep(10L, OnboardingStep.OTHER, Map.of("pregnancyStatus", "NONE", "childCount", 2));
        on("2027-05-02").putAnswer(10L, OnboardingStep.OTHER, "maritalStatus", "MARRIED");

        on("2027-06-29").removeExpired(10L);

        assertThat(store.allAnswers(10L).get(OnboardingStep.OTHER))
                .isEqualTo(Map.of("childCount", 2, "maritalStatus", "MARRIED"));
    }

    @Test
    void 임신과_출산에_다시_답하면_그날부터_여섯_달을_센다() {
        on("2026-12-29").saveStep(10L, OnboardingStep.OTHER, Map.of("pregnancyStatus", "NONE"));
        on("2027-05-01").saveStep(10L, OnboardingStep.OTHER, Map.of("pregnancyStatus", "PREGNANT"));
        on("2026-12-29").putAnswer(11L, OnboardingStep.OTHER, "pregnancyStatus", "NONE");
        on("2027-05-01").putAnswer(11L, OnboardingStep.OTHER, "pregnancyStatus", "NONE");

        for (long memberId : new long[]{10L, 11L}) {
            on("2027-06-29").removeExpired(memberId);
            assertThat(store.allAnswers(memberId).get(OnboardingStep.OTHER)).containsKey("pregnancyStatus");
            on("2027-11-01").removeExpired(memberId);
            assertThat(store.allAnswers(memberId).get(OnboardingStep.OTHER)).isEmpty();
        }
    }

    /** '응답 안 함'은 다시 묻지 않기로 한 답이다. 건강 정보도 들어 있지 않다. */
    @Test
    void 응답_안_함은_시간이_지나도_지우지_않는다() {
        on("2026-12-29").saveStep(10L, OnboardingStep.OTHER, Map.of("pregnancyStatus", "DECLINED"));

        on("2028-12-29").removeExpired(10L);

        assertThat(store.allAnswers(10L).get(OnboardingStep.OTHER)).isEqualTo(Map.of("pregnancyStatus", "DECLINED"));
    }

    /** 오늘이 그날인 저장소 */
    private OnboardingStore on(String today) {
        return new OnboardingStore(onboardingRepo, answerRepo, codec, memberRepository,
                Clock.fixed(LocalDate.parse(today).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    }

    @Test
    void header_defaults_for_unknown_member() {
        assertThat(store.header(77L))
                .isEqualTo(new OnboardingStore.Header(OnboardingStatus.NOT_STARTED, Segment.DEFAULT, null));
    }
}
