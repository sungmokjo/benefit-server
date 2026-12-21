package com.example.benefit.schedule;

import com.example.benefit.schedule.dto.ScheduleResponse;

import java.time.LocalDate;
import java.util.Set;

/**
 * 신청 일정(캘린더) 서비스 계약 (NTF-01·NTF-02·MY-01, API-051).
 */
public interface ScheduleService {

    /** 기간은 from~to(양 끝 포함) 최대 93일. include가 비면 둘 다. 잘못된 기간은 400 INVALID_INPUT. */
    ScheduleResponse schedules(Long memberId, LocalDate from, LocalDate to, Set<ScheduleInclude> include);
}
