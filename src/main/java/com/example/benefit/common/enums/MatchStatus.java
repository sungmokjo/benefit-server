package com.example.benefit.common.enums;

/**
 * 신청 가능성(판정) 상태 (명세 5장 ELG-02). 위에서부터 평가해 처음 해당하는 상태.
 * 값과 문구는 프론트 화면(benefit-client {@code statusLabel.js})과 같다.
 * 중복 수혜 제한이 걸리면 '추가 정보 확인 필요'로 보고 근거에 '중복 수혜' 항목을 붙인다.
 * 검수된 조건이 없어 판정하지 않은 정책은 상태가 없다(null, 화면의 '판정 정보 없음').
 */
public enum MatchStatus {
    INELIGIBLE("해당하지 않음"),
    UPCOMING("모집 예정"),
    CLOSED("신청 기간 종료"),
    PARTIAL("일부 조건 미충족"),
    NEEDS_INFO("추가 정보 확인 필요"),
    LIKELY("신청 가능성 높음");

    private final String label;

    MatchStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
