package com.example.benefit.common.enums;

/**
 * 신청 가능성(판정) 상태 (명세 5장 ELG-02). 위에서부터 평가해 처음 해당하는 상태.
 */
public enum MatchStatus {
    NOT_ELIGIBLE("대상 아님"),
    UPCOMING("모집 예정"),
    CLOSED("신청 기간 종료"),
    PARTIAL("일부 조건 미충족"),
    NEEDS_INFO("추가 정보 확인 필요"),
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
