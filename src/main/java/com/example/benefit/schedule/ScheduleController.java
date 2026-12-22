package com.example.benefit.schedule;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.schedule.dto.ScheduleResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 신청 일정(캘린더) API (S10, 회원) / 담당: 이다원.
 * API-051 GET /api/v1/me/schedules?from=YYYY-MM-DD&to=YYYY-MM-DD&include=FAVORITES,APPLICATIONS
 */
@RestController
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping("/api/v1/me/schedules")
    public ApiResponse<ScheduleResponse> schedules(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String include) {
        return ApiResponse.of(scheduleService.schedules(CurrentMember.id(), from, to, parseInclude(include)));
    }

    /** "FAVORITES,APPLICATIONS" → 집합. 비었으면 빈 집합(=둘 다), 모르는 값은 400. */
    static Set<ScheduleInclude> parseInclude(String include) {
        Set<ScheduleInclude> out = EnumSet.noneOf(ScheduleInclude.class);
        if (include == null || include.isBlank()) {
            return out;
        }
        for (String part : include.split(",")) {
            String value = part.strip().toUpperCase(Locale.ROOT);
            if (value.isEmpty()) {
                continue;
            }
            try {
                out.add(ScheduleInclude.valueOf(value));
            } catch (IllegalArgumentException e) {
                throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                        List.of(new ApiException.FieldError("include", "FORMAT", "FAVORITES, APPLICATIONS 중에서 골라 주세요")));
            }
        }
        return out;
    }
}
