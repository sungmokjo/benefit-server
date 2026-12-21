package com.example.benefit.privacy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 개인정보 항목 목록 (API-022·025, PRF-02). 화면 순서대로 둔다.
 * ACCOUNT: 회원(members) 정보 — 지울 수 없고 탈퇴로만 파기한다.
 * PROFILE: 상황 입력(온보딩) 응답 — 암호화 저장. required면 지울 수 없다.
 * 목록에 없는 키라도 응답에 저장돼 있으면 {@link #fallback(String)}으로 보여 준다.
 * TODO(온보딩 질문이 확정되면): 단계별 질문 key를 여기에 더한다.
 */
final class PrivacyItemCatalog {

    static final String RETENTION_UNTIL_WITHDRAWAL = "탈퇴 시 즉시 파기";

    enum Source { ACCOUNT, PROFILE }

    record Item(String key, String label, String purpose, Source source, boolean required) {

        boolean deletable() {
            return source == Source.PROFILE && !required;
        }

        boolean encrypted() {
            return source == Source.PROFILE;
        }
    }

    static final List<Item> ITEMS = List.of(
            new Item("name", "이름(소셜 프로필)", "회원 식별", Source.ACCOUNT, true),
            new Item("email", "이메일", "회원 식별·안내 연락", Source.ACCOUNT, true),
            new Item("socialAccount", "소셜 로그인 계정", "로그인", Source.ACCOUNT, true),
            new Item("birthYearMonth", "태어난 연월", "만 14세 확인·나이 조건 판정", Source.PROFILE, true),
            new Item("regionCode", "거주 지역", "지역 조건 판정", Source.PROFILE, true),
            new Item("gender", "성별", "성별 조건 판정", Source.PROFILE, false)
    );

    private static final Map<String, Item> BY_KEY = new LinkedHashMap<>();

    static {
        ITEMS.forEach(item -> BY_KEY.put(item.key(), item));
    }

    private PrivacyItemCatalog() {
    }

    static Optional<Item> find(String key) {
        return Optional.ofNullable(BY_KEY.get(key));
    }

    /** 목록에 없지만 상황 입력에 저장된 항목. */
    static Item fallback(String key) {
        return new Item(key, key, "맞춤 혜택 판정", Source.PROFILE, false);
    }
}
