package com.example.benefit.domain.member.entity;

/**
 * 탈퇴 이유 (API-026, 선택). 화면 "떠나시는 이유"와 맞춘다.
 */
public enum WithdrawalReason {
    NO_USEFUL_BENEFIT("원하는 혜택 정보가 없어요"),
    INACCURATE_RESULT("판정 결과가 정확하지 않아요"),
    HARD_TO_USE("사용하기 어려워요"),
    TOO_MANY_NOTIFICATIONS("알림이 너무 많아요"),
    PRIVACY_CONCERN("개인정보가 걱정돼요"),
    ALREADY_RECEIVED("필요한 혜택을 이미 받았어요"),
    OTHER("기타");

    private final String label;

    WithdrawalReason(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
