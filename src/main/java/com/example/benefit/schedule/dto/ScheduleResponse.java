package com.example.benefit.schedule.dto;

import com.example.benefit.schedule.ScheduleEventType;

import java.time.LocalDate;
import java.util.List;

/**
 * API-051 신청 일정(캘린더).
 * events: 기간 안의 일정(날짜·시각 순). time은 "HH:mm", 없으면 null.
 * unknownSchedules: 상시이거나 기간 정보가 없어 캘린더에 못 올린 정책 — 기간과 관계없이 모두 준다.
 */
public record ScheduleResponse(List<Event> events, List<UnknownSchedule> unknownSchedules) {

    public record Event(LocalDate date, String time, ScheduleEventType type, String label,
                        Long policyId, String policyName) {
    }

    public record UnknownSchedule(Long policyId, String policyName, String text) {
    }
}
