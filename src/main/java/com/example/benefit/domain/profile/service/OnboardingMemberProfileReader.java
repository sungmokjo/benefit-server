package com.example.benefit.domain.profile.service;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.onboarding.OnboardingStore;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 상황 입력(ONB-03)·내 정보(PRF-01)가 {@link OnboardingStore}에 저장한 응답을 읽어
 * 판정·비교용 {@link MemberProfile}로 조립한다. 저장소가 생겨 기본 구현
 * ({@link UnavailableMemberProfileReader})을 대체하므로 {@link Primary}로 우선한다.
 *
 * <p>응답 키는 내 정보 조회(API-018)의 필드명이다. 현재 질문이 확정된 키는 BASIC 단계({@code regionCode} 등)뿐이고,
 * 가구원 수·소득·학자금 구간 키는 해당 단계 질문이 확정되면 그대로 잡히도록 방어적으로 읽는다
 * (값이 없거나 형이 맞지 않으면 null → 판정에서는 '정보 없음'으로 다뤄진다).
 */
@Primary
@Component
class OnboardingMemberProfileReader implements MemberProfileReader {

    private static final String REGION_CODE = "regionCode";
    private static final String HOUSEHOLD_SIZE = "householdSize";
    private static final String MONTHLY_INCOME = "monthlyIncome";
    private static final String RECOGNIZED_INCOME = "recognizedIncome";
    private static final String KOSAF_BRACKET = "kosafBracket";

    private final OnboardingStore store;

    OnboardingMemberProfileReader(OnboardingStore store) {
        this.store = store;
    }

    @Override
    public Optional<MemberProfile> read(Long memberId) {
        Map<OnboardingStep, Map<String, Object>> byStep = store.allAnswers(memberId);
        if (byStep.isEmpty()) {
            return Optional.empty();
        }

        // 모든 단계 응답을 하나로 모은다. 키가 API-018 필드명이라 조건부 서류·나이 등은 attributes에서 직접 읽는다.
        // (regionCode·householdSize·소득·학자금 구간은 아래에서 전용 필드로도 뽑되, 미응답 라벨 등을 위해 원값도 남긴다.)
        Map<String, Object> attributes = new LinkedHashMap<>();
        byStep.values().forEach(values -> values.forEach((key, value) -> {
            if (value != null) {
                attributes.put(key, value);
            }
        }));

        return Optional.of(new MemberProfile(
                text(attributes.get(REGION_CODE)),
                attributes,
                integer(attributes.get(HOUSEHOLD_SIZE)),
                amount(attributes.get(MONTHLY_INCOME)),
                amount(attributes.get(RECOGNIZED_INCOME)),
                kosaf(attributes.get(KOSAF_BRACKET))));
    }

    /** 공백이 아닌 문자열만. 그 외(없음·다른 형)는 null. */
    private static String text(Object value) {
        return value instanceof String s && !s.isBlank() ? s.strip() : null;
    }

    private static Integer integer(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String s) {
            try {
                return Integer.valueOf(s.strip());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * 금액 응답. {@code {mode, amount, min, max}} 형태의 맵, 또는 {@code "UNKNOWN"}·{@code "DECLINED"} 마커 문자열을
     * {@link AmountAnswer}로 바꾼다. 알 수 없으면 null.
     */
    private static AmountAnswer amount(Object value) {
        if (value instanceof Map<?, ?> map) {
            AmountAnswer.Mode mode = mode(map.get("mode"));
            if (mode == null) {
                return null;
            }
            return new AmountAnswer(mode, longValue(map.get("amount")), longValue(map.get("min")), longValue(map.get("max")));
        }
        if (value instanceof String s) {
            AmountAnswer.Mode mode = mode(s);
            return mode == null ? null : AmountAnswer.of(mode);
        }
        return null;
    }

    private static AmountAnswer.Mode mode(Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            return AmountAnswer.Mode.valueOf(raw.toString().strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String s) {
            try {
                return Long.valueOf(s.strip());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static KosafBracket kosaf(Object value) {
        if (value instanceof String s) {
            try {
                return KosafBracket.valueOf(s.strip());
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        return null;
    }
}
