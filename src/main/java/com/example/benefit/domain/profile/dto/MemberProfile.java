package com.example.benefit.domain.profile.dto;

import java.util.Map;

/**
 * 다른 기능이 읽는 회원 상황 정보.
 *
 * @param sigunguCode   거주 시·군·구 행정표준코드(관할 기관 선택용). 모르면 null
 * @param attributes    조건부 서류 판단용 프로필 값(예: separateHousehold=true). 값이 없거나 UNKNOWN·DECLINED면 판단 불가
 * @param householdSize 가구원 수. 입력 전이면 null
 * @param monthlyIncome 가구 월평균 소득(세전). 입력 전이면 null
 */
public record MemberProfile(String sigunguCode, Map<String, Object> attributes,
                            Integer householdSize, AmountAnswer monthlyIncome) {

    public MemberProfile {
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    public MemberProfile(String sigunguCode, Map<String, Object> attributes) {
        this(sigunguCode, attributes, null, null);
    }
}
