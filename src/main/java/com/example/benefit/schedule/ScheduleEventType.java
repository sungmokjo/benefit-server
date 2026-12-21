package com.example.benefit.schedule;

/** API-051 일정 종류. */
public enum ScheduleEventType {
    APPLY_START("신청 시작"),
    APPLY_END("신청 마감"),
    EXTRA_DEADLINE("추가 마감"),
    RESULT_ANNOUNCEMENT("결과 발표");

    private final String label;

    ScheduleEventType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
