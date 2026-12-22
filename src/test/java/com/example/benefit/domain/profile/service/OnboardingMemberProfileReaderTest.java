package com.example.benefit.domain.profile.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.onboarding.OnboardingStore;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link OnboardingMemberProfileReader}가 온보딩 저장소 응답을 {@link MemberProfile}로 조립하는지 검증.
 * 응답이 없으면 '정보 없음', 저장된 값은 전용 필드와 attributes 양쪽으로 읽힌다.
 */
@SpringBootTest
@Transactional
class OnboardingMemberProfileReaderTest {

    @Autowired
    private OnboardingStore store;

    @Autowired
    private MemberProfileReader reader;

    @Test
    void onboarding_backed_reader_is_primary() {
        assertThat(reader).isInstanceOf(OnboardingMemberProfileReader.class);
    }

    @Test
    void no_answers_returns_empty() {
        assertThat(reader.read(999L)).isEmpty();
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
    void household_and_income_and_kosaf_are_mapped_to_typed_fields() {
        store.saveStep(2L, OnboardingStep.HOUSEHOLD, Map.of("householdSize", 3));
        Map<String, Object> economy = new HashMap<>();
        economy.put("monthlyIncome", Map.of("mode", "AMOUNT", "amount", 2_500_000));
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
    void income_marker_and_unknown_kosaf_become_null_or_marker() {
        Map<String, Object> economy = new HashMap<>();
        economy.put("monthlyIncome", "DECLINED");
        economy.put("kosafBracket", "UNKNOWN");
        store.saveStep(3L, OnboardingStep.ECONOMY, economy);

        MemberProfile profile = reader.read(3L).orElseThrow();

        assertThat(profile.monthlyIncome()).isEqualTo(AmountAnswer.of(AmountAnswer.Mode.DECLINED));
        assertThat(profile.kosafBracket()).isNull();
        // 원값은 attributes에 남아 미응답 라벨 판단에 쓰인다.
        assertThat(profile.attributes()).containsEntry("kosafBracket", "UNKNOWN");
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
