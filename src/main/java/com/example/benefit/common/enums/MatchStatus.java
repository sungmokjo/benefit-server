package com.example.benefit.common.enums;

/**
 * 신청 가능성(판정) 상태 (명세 5장 ELG-02). 위에서부터 평가해 처음 해당하는 상태.
 */
public enum MatchStatus {
    NOT_ELIGIBLE("대상 아님"),
    UPCOMING("모집 예정"),
    CLOSED("신청 기간 종료"),
    PARTIAL("일부 조건 미충족"),
    /** 회원이 내 정보나 보완 질문에 답하면 판정이 달라질 수 있다. */
    NEEDS_INFO("추가 정보 확인 필요"),
    /** 맞춰 볼 수 있는 조건은 모두 맞고, 남은 조건이나 신청 기간은 공고를 읽어야 안다. 회원에게 지금 물을 것은 없다('모름'으로 답한 조건도 여기). */
    NOTICE_CHECK("공고 확인 필요"),
    /** 맞춰 볼 수 있는 조건은 모두 맞지만, 받고 있거나 신청한 정책과 함께 받지 못할 수 있다. 공고에서 볼 다른 조건이 남아 있을 수도 있다. */
    DUPLICATE_CHECK("중복 수혜 제한 확인 필요"),
    LIKELY("신청 가능성 높음"),
    NOT_JUDGED("공식 공고 확인 필요");

    private final String label;

    MatchStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
