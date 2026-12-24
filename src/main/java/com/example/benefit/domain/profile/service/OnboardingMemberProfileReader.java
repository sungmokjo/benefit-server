package com.example.benefit.domain.profile.service;

import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.profile.dto.AmountAnswer;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.referencevalue.entity.KosafBracket;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.privacy.ProcessingSuspension;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 상황 입력(ONB-03)·내 정보(PRF-01)가 {@link OnboardingStore}에 저장한 응답을 읽어
 * 판정·비교용 {@link MemberProfile}로 조립하는 {@link MemberProfileReader} 구현.
 *
 * <p>응답 키는 판정 엔진({@code ConditionEvaluator})이 읽는 필드명과 맞춘다:
 * {@code sigunguCode}(없으면 온보딩 질문 키 {@code regionCode}로 폴백), {@code householdSize},
 * {@code householdMonthlyIncome}, {@code recognizedIncome}, {@code kosafBracket}.
 * 그 밖의 응답은 {@code attributes}(API-018 필드명)로 넘겨 조건부 서류·나이 등이 직접 읽는다.
 *
 * <p>상황 입력을 하지 않았어도 가입 때 받은 {@code members.birth_year_month}로 {@code birthYearMonth}를
 * 채워 나이 조건은 판정되게 한다. 채울 값이 하나도 없을 때만 '정보 없음'({@link Optional#empty()})이다.
 *
 * <p>개인정보 처리 정지 중인 회원(PRF-02)도 '정보 없음'으로 준다. 판정·분류·비교·AI 예시처럼 회원 상황을 쓰는 기능은 모두
 * 여기서 읽으므로, 여기서 막으면 새 기능도 함께 멈춘다.
 */
@Component
class OnboardingMemberProfileReader implements MemberProfileReader {

    private static final String REGION_CODE = "regionCode";
    private static final String SIGUNGU_CODE = "sigunguCode";
    private static final String HOUSEHOLD_SIZE = "householdSize";
    private static final String HOUSEHOLD_MONTHLY_INCOME = "householdMonthlyIncome";
    private static final String RECOGNIZED_INCOME = "recognizedIncome";
    private static final String KOSAF_BRACKET = "kosafBracket";

    private final OnboardingStore store;
    private final MemberRepository memberRepository;
    private final ProcessingSuspension processingSuspension;

    OnboardingMemberProfileReader(OnboardingStore store, MemberRepository memberRepository,
                                  ProcessingSuspension processingSuspension) {
        this.store = store;
        this.memberRepository = memberRepository;
        this.processingSuspension = processingSuspension;
    }

    @Override
    public Optional<MemberProfile> read(Long memberId) {
        if (processingSuspension.isActive(memberId)) {
            return Optional.empty();
        }
        // 모든 단계 응답을 하나로 모은다. 키가 API-018 필드명이라 조건부 서류·나이 등은 attributes에서 직접 읽는다.
        Map<String, Object> attributes = new LinkedHashMap<>();
        store.allAnswers(memberId).values().forEach(values -> values.forEach((key, value) -> {
            if (value != null) {
                attributes.put(key, value);
            }
        }));

        // 상황 입력에 생년월이 없으면 가입 정보로 채운다 → 나이 조건은 상황 입력 없이도 판정된다.
        if (!attributes.containsKey(ProfileAttributes.BIRTH_YEAR_MONTH)) {
            memberRepository.findById(memberId)
                    .map(Member::getBirthYearMonth)
                    .filter(value -> value != null && !value.isBlank())
                    .ifPresent(value -> attributes.put(ProfileAttributes.BIRTH_YEAR_MONTH, value));
        }

        if (attributes.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(new MemberProfile(
                firstText(attributes.get(SIGUNGU_CODE), attributes.get(REGION_CODE)),
                attributes,
                integer(attributes.get(HOUSEHOLD_SIZE)),
                amount(attributes.get(HOUSEHOLD_MONTHLY_INCOME)),
                amount(attributes.get(RECOGNIZED_INCOME)),
                kosaf(attributes.get(KOSAF_BRACKET))));
    }

    /** 앞에서부터 공백이 아닌 첫 문자열. 모두 비면 null. */
    private static String firstText(Object... values) {
        for (Object value : values) {
            String text = text(value);
            if (text != null) {
                return text;
            }
        }
        return null;
    }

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
     * 금액 응답. 맨 숫자({@code 2500000}), {@code {mode, amount, min, max}} 맵,
     * {@code "UNKNOWN"}·{@code "DECLINED"} 마커 문자열을 {@link AmountAnswer}로 바꾼다. 알 수 없으면 null.
     */
    private static AmountAnswer amount(Object value) {
        if (value instanceof Number number) {
            return AmountAnswer.exact(number.longValue());
        }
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
