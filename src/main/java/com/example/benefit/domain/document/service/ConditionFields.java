package com.example.benefit.domain.document.service;

import com.example.benefit.onboarding.OnboardingService;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 조건 규칙이 비교할 수 있는 회원 정보 이름.
 * 여기 없는 이름으로 저장하면 비교할 값이 늘 비어, 그 서류가 모든 회원에게 '내게 필요'로 나온다.
 */
@Component
@RequiredArgsConstructor
class ConditionFields {

    /** 내 정보 조회(API-018)에 정해 둔 항목. 아직 묻지 않는 것도 있다. 거주 지역은 시·도든 시·군·구든 regionCode로 저장된다. */
    private static final List<String> PROFILE_ITEMS = List.of(
            "birthYearMonth", "regionCode", "gender",
            "householdSize", "householdType", "separateHousehold",
            "educationLevel", "enrollmentStatus", "schoolType", "grade",
            "householdMonthlyIncome", "recognizedIncome", "assetRange", "kosafBracket",
            "employmentStatus", "employmentStartYearMonth",
            "housingType", "homeless", "monthlyRentRange",
            "maritalStatus", "marriageYear", "childCount",
            "disability", "veteran", "multicultural", "northKoreanDefector");

    private final OnboardingService onboardingService;

    /** 상황 입력에 새 질문이 생기면 그 이름도 저절로 들어온다. */
    Set<String> names() {
        Set<String> names = new LinkedHashSet<>(PROFILE_ITEMS);
        onboardingService.getQuestions().steps()
                .forEach(step -> step.questions().forEach(question -> names.add(question.key())));
        return names;
    }
}
