package com.example.benefit.domain.profile.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.entity.SocialProvider;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.onboarding.OnboardingStore;
import java.time.Instant;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link OnboardingMemberProfileReader}가 온보딩 저장소·가입 정보를 {@link MemberProfile}로 조립하는지 검증.
 * 판정 엔진이 읽는 키(sigunguCode·householdMonthlyIncome 등)로 매핑하고, 상황 입력이 없어도
 * members.birth_year_month로 나이 판정이 되게 한다.
 */
@SpringBootTest
@Transactional
class OnboardingMemberProfileReaderTest {

    @Autowired
    private OnboardingStore store;

    @Autowired
    private MemberProfileReader reader;

    @Autowired
    private MemberRepository memberRepository;

    private Long memberWithBirth(String birthYearMonth) {
        Member member = Member.socialSignup(SocialProvider.KAKAO, "p-" + birthYearMonth + "-" + System.nanoTime(),
                null, null, YearMonth.parse(birthYearMonth), Instant.now());
        return memberRepository.save(member).getId();
    }

    @Test
    void reader_bean_is_onboarding_backed() {
        assertThat(reader).isInstanceOf(OnboardingMemberProfileReader.class);
    }

    @Test
    void no_data_returns_empty() {
        assertThat(reader.read(999_999L)).isEmpty();
    }

    @Test
    void basic_region_maps_to_sigungu_and_other_values_stay_in_attributes() {
        store.saveStep(1L, OnboardingStep.BASIC, Map.of(
                "regionCode", "11110",
                "gender", "FEMALE",
                "birthYearMonth", "1998-05"));

        MemberProfile profile = reader.read(1L).orElseThrow();

        assertThat(profile.sigunguCode()).isEqualTo("11110");
        assertThat(profile.attributes())
                .containsEntry("gender", "FEMALE")
                .containsEntry("birthYearMonth", "1998-05")
                .containsEntry("regionCode", "11110");
    }

    @Test
    void sigungu_code_takes_precedence_over_region_code() {
        store.saveStep(1L, OnboardingStep.BASIC, Map.of(
                "sigunguCode", "48170",
                "regionCode", "11110"));

        assertThat(reader.read(1L).orElseThrow().sigunguCode()).isEqualTo("48170");
    }

    @Test
    void household_and_income_and_kosaf_are_mapped_to_typed_fields() {
        store.saveStep(2L, OnboardingStep.HOUSEHOLD, Map.of("householdSize", 3));
        Map<String, Object> economy = new HashMap<>();
        economy.put("householdMonthlyIncome", Map.of("mode", "AMOUNT", "amount", 2_500_000));
        economy.put("recognizedIncome", Map.of("mode", "RANGE", "min", 1_000_000, "max", 2_000_000));
        economy.put("kosafBracket", "NA");
        store.saveStep(2L, OnboardingStep.ECONOMY, economy);

        MemberProfile profile = reader.read(2L).orElseThrow();

        assertThat(profile.householdSize()).isEqualTo(3);
        assertThat(profile.monthlyIncome()).isEqualTo(AmountAnswer.exact(2_500_000));
        assertThat(profile.recognizedIncome()).isEqualTo(AmountAnswer.range(1_000_000, 2_000_000));
        assertThat(profile.kosafBracket()).isEqualTo(KosafBracket.NA);
    }

    @Test
    void plain_number_income_is_mapped_as_exact_amount() {
        store.saveStep(5L, OnboardingStep.ECONOMY, Map.of("householdMonthlyIncome", 3_000_000));

        assertThat(reader.read(5L).orElseThrow().monthlyIncome()).isEqualTo(AmountAnswer.exact(3_000_000));
    }

    @Test
    void income_marker_and_unknown_kosaf_become_marker_or_null() {
        Map<String, Object> economy = new HashMap<>();
        economy.put("householdMonthlyIncome", "DECLINED");
        economy.put("kosafBracket", "UNKNOWN");
        store.saveStep(3L, OnboardingStep.ECONOMY, economy);

        MemberProfile profile = reader.read(3L).orElseThrow();

        assertThat(profile.monthlyIncome()).isEqualTo(AmountAnswer.of(AmountAnswer.Mode.DECLINED));
        assertThat(profile.kosafBracket()).isNull();
        // 원값은 attributes에 남아 미응답 라벨 판단에 쓰인다.
        assertThat(profile.attributes()).containsEntry("kosafBracket", "UNKNOWN");
    }

    @Test
    void birth_year_month_falls_back_to_member_when_onboarding_has_none() {
        Long memberId = memberWithBirth("1990-03");

        MemberProfile profile = reader.read(memberId).orElseThrow();

        assertThat(profile.attributes()).containsEntry("birthYearMonth", "1990-03");
        assertThat(profile.sigunguCode()).isNull();
    }

    @Test
    void onboarding_birth_year_month_wins_over_member() {
        Long memberId = memberWithBirth("1990-03");
        store.saveStep(memberId, OnboardingStep.BASIC, Map.of("birthYearMonth", "2001-09"));

        assertThat(reader.read(memberId).orElseThrow().attributes())
                .containsEntry("birthYearMonth", "2001-09");
    }

    @Test
    void partial_answers_keep_other_fields_null() {
        store.saveStep(4L, OnboardingStep.BASIC, Map.of("regionCode", "48170"));

        Optional<MemberProfile> profile = reader.read(4L);

        assertThat(profile).isPresent();
        assertThat(profile.get().sigunguCode()).isEqualTo("48170");
        assertThat(profile.get().householdSize()).isNull();
        assertThat(profile.get().monthlyIncome()).isNull();
        assertThat(profile.get().kosafBracket()).isNull();
    }
}
