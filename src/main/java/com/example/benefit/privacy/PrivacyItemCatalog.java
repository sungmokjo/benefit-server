package com.example.benefit.privacy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 개인정보 항목 목록 (API-022·025, PRF-02). 화면 순서대로 둔다.
 * 상황 입력 항목 키는 내 정보 조회(API-018) 필드명이다.
 * ACCOUNT: 회원(members) 정보 — 지울 수 없고 탈퇴로만 파기한다.
 * PROFILE: 상황 입력(온보딩) 응답 — 암호화 저장. required면 지울 수 없다.
 * 한 항목이 여러 키로 저장될 수 있다(예: 거주 지역 = sigunguCode·sidoCode, 지금 온보딩 질문 키 regionCode).
 * 목록에 없는 키라도 응답에 저장돼 있으면 {@link #fallback(String)}으로 보여 준다.
 */
final class PrivacyItemCatalog {

    static final String RETENTION_UNTIL_WITHDRAWAL = "탈퇴 시 즉시 파기";
    static final String RETENTION_SENSITIVE = "동의 철회 또는 탈퇴 시 즉시 파기";

    enum Source { ACCOUNT, PROFILE }

    /** keys의 첫 키가 항목 키(itemKey), 나머지는 같은 항목으로 보는 저장 키. */
    record Item(List<String> keys, String label, String purpose, Source source, boolean required, String retention) {

        Item(List<String> keys, String label, String purpose, Source source, boolean required) {
            this(keys, label, purpose, source, required, RETENTION_UNTIL_WITHDRAWAL);
        }

        String key() {
            return keys.get(0);
        }

        boolean deletable() {
            return source == Source.PROFILE && !required;
        }

        boolean encrypted() {
            return source == Source.PROFILE;
        }
    }

    static final List<Item> ITEMS = List.of(
            // 회원 정보
            account("name", "이름(소셜 프로필)", "회원 식별"),
            account("email", "이메일", "회원 식별·안내 연락"),
            account("socialAccount", "소셜 로그인 계정", "로그인"),
            // 기본 (BASIC)
            required(List.of("birthYearMonth"), "태어난 연월", "만 14세 확인·나이 조건 판정"),
            required(List.of("sigunguCode", "sidoCode", "regionCode"), "거주 지역", "지역 조건 판정·관할 기관 안내"),
            optional("gender", "성별", "성별 조건 판정"),
            // 가구 (HOUSEHOLD)
            optional("householdSize", "가구원 수", "가구원 수 조건 판정·소득 기준 계산"),
            optional("householdType", "가구 형태", "가구 형태 조건 판정"),
            optional("separateHousehold", "세대 분리 여부", "세대 분리 조건 판정·필요 서류 안내"),
            // 학력 (EDUCATION)
            optional("educationLevel", "최종 학력", "학력 조건 판정"),
            optional("enrollmentStatus", "재학 상태", "재학 조건 판정"),
            optional("schoolType", "학교 유형", "학교 유형 조건 판정"),
            optional("grade", "학년", "학년 조건 판정"),
            // 경제 (ECONOMY)
            optional("householdMonthlyIncome", "가구 월평균 소득", "소득 조건 판정"),
            optional("welfareStatus", "기초생활수급·차상위 여부", "수급 자격 조건 판정"),
            optional("recognizedIncome", "소득인정액", "소득인정액 조건 판정"),
            optional("assetRange", "재산 범위", "재산 조건 판정"),
            optional("kosafBracket", "학자금 지원구간", "학자금 지원구간 조건 판정"),
            // 취업 (EMPLOYMENT)
            optional("employmentStatus", "취업 상태", "취업 조건 판정"),
            optional("workField", "하는 일이나 준비하는 일", "농어업·창업·예술 활동 조건 판정"),
            optional("employmentStartYearMonth", "취업 시작 연월", "재직 기간 조건 판정"),
            // 주거 (HOUSING)
            optional("housingType", "주거 형태", "주거 형태 조건 판정"),
            optional("homeless", "무주택 여부", "무주택 조건 판정"),
            optional("monthlyRentRange", "월세 범위", "월세 조건 판정"),
            // 기타 (OTHER)
            optional("maritalStatus", "혼인 상태", "혼인 조건 판정"),
            optional("childCount", "자녀 수", "자녀 수 조건 판정"),
            optional("youngestChildBirthYearMonth", "막내 자녀가 태어난 연월", "자녀 나이 조건 판정"),
            // 민감정보 (OTHER) — 민감정보 처리 동의가 있어야 저장된다
            sensitive("disability", "장애 여부", "장애 관련 조건 판정"),
            sensitive("veteran", "국가보훈 대상 여부", "국가보훈 관련 조건 판정"),
            sensitive("multicultural", "다문화가정 여부", "다문화가정 관련 조건 판정"),
            sensitive("northKoreanDefector", "북한이탈주민 여부", "북한이탈주민 관련 조건 판정"),
            new Item(List.of("pregnancyStatus"), "임신·출산 여부", "임신·출산 관련 조건 판정", Source.PROFILE, false,
                    "답한 지 6개월 뒤, " + RETENTION_SENSITIVE)
    );

    private static final Map<String, Item> BY_KEY = new LinkedHashMap<>();

    static {
        ITEMS.forEach(item -> item.keys().forEach(key -> BY_KEY.put(key, item)));
    }

    private PrivacyItemCatalog() {
    }

    /** 항목 키나 같은 항목의 저장 키로 찾는다. */
    static Optional<Item> find(String key) {
        return Optional.ofNullable(BY_KEY.get(key));
    }

    /** 목록에 없지만 상황 입력에 저장된 항목. */
    static Item fallback(String key) {
        return new Item(List.of(key), key, "맞춤 혜택 판정", Source.PROFILE, false);
    }

    private static Item account(String key, String label, String purpose) {
        return new Item(List.of(key), label, purpose, Source.ACCOUNT, true);
    }

    private static Item required(List<String> keys, String label, String purpose) {
        return new Item(keys, label, purpose, Source.PROFILE, true);
    }

    private static Item sensitive(String key, String label, String purpose) {
        return new Item(List.of(key), label, purpose, Source.PROFILE, false, RETENTION_SENSITIVE);
    }

    private static Item optional(String key, String label, String purpose) {
        return new Item(List.of(key), label, purpose, Source.PROFILE, false);
    }
}
