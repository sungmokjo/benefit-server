package com.example.benefit.schedule;

import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.schedule.dto.ScheduleResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * {@link ScheduleService} 구현체. 관심 정책과 신청 중(준비 중·신청 완료·심사 중) 정책의 신청 시작·마감을 모은다.
 * 원천에서 사라진 정책은 일정이 없어 뺀다.
 * TODO(정책별 추가 마감·결과 발표일 데이터가 생기면): EXTRA_DEADLINE·RESULT_ANNOUNCEMENT를 더한다.
 */
@Service
@Transactional(readOnly = true)
public class ScheduleServiceImpl implements ScheduleService {

    static final int MAX_DAYS = 93;
    static final String UNKNOWN_TEXT = "공식 일정 확인 필요";
    static final Set<ApplicationStatus> IN_PROGRESS =
            EnumSet.of(ApplicationStatus.PREPARING, ApplicationStatus.APPLIED, ApplicationStatus.UNDER_REVIEW);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final FavoriteService favoriteService;
    private final ScheduleApplicationReader applicationReader;
    private final PolicyRepository policyRepository;

    public ScheduleServiceImpl(FavoriteService favoriteService, ScheduleApplicationReader applicationReader,
                               PolicyRepository policyRepository) {
        this.favoriteService = favoriteService;
        this.applicationReader = applicationReader;
        this.policyRepository = policyRepository;
    }

    @Override
    public ScheduleResponse schedules(Long memberId, LocalDate from, LocalDate to, Set<ScheduleInclude> include) {
        validateRange(from, to);
        Set<ScheduleInclude> sources = (include == null || include.isEmpty()) ? EnumSet.allOf(ScheduleInclude.class) : include;

        Set<Long> policyIds = new LinkedHashSet<>();
        if (sources.contains(ScheduleInclude.FAVORITES)) {
            policyIds.addAll(favoriteService.policyIds(memberId));
        }
        if (sources.contains(ScheduleInclude.APPLICATIONS)) {
            policyIds.addAll(applicationReader.findPolicyIds(memberId, IN_PROGRESS));
        }
        if (policyIds.isEmpty()) {
            return new ScheduleResponse(List.of(), List.of());
        }

        List<ScheduleResponse.Event> events = new ArrayList<>();
        List<ScheduleResponse.UnknownSchedule> unknown = new ArrayList<>();
        List<Policy> policies = policyRepository.findByIdIn(policyIds).stream()
                .sorted(Comparator.comparing(Policy::getId))
                .toList();
        for (Policy p : policies) {
            if (p.isApplyAlwaysOpen() || (p.getApplyStartAt() == null && p.getApplyEndAt() == null)) {
                String text = p.getApplyPeriodText() == null || p.getApplyPeriodText().isBlank()
                        ? UNKNOWN_TEXT : p.getApplyPeriodText().strip();
                unknown.add(new ScheduleResponse.UnknownSchedule(p.getId(), p.getName(), text));
                continue;
            }
            addIfInRange(events, p, p.getApplyStartAt(), ScheduleEventType.APPLY_START, from, to);
            addIfInRange(events, p, p.getApplyEndAt(), ScheduleEventType.APPLY_END, from, to);
        }
        events.sort(Comparator.comparing(ScheduleResponse.Event::date)
                .thenComparing(ScheduleResponse.Event::time, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(ScheduleResponse.Event::policyId));
        return new ScheduleResponse(events, unknown);
    }

    private static void addIfInRange(List<ScheduleResponse.Event> events, Policy p, LocalDateTime at,
                                     ScheduleEventType type, LocalDate from, LocalDate to) {
        if (at == null) {
            return;
        }
        LocalDate date = at.toLocalDate();
        if (date.isBefore(from) || date.isAfter(to)) {
            return;
        }
        events.add(new ScheduleResponse.Event(date, at.toLocalTime().format(HH_MM), type, type.label(),
                p.getId(), p.getName()));
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null) {
            throw invalid("from", "REQUIRED", "시작일을 넣어 주세요");
        }
        if (to == null) {
            throw invalid("to", "REQUIRED", "종료일을 넣어 주세요");
        }
        if (to.isBefore(from)) {
            throw invalid("to", "RANGE", "종료일은 시작일 이후여야 해요");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw invalid("to", "RANGE", "기간은 최대 " + MAX_DAYS + "일이에요");
        }
    }

    private static ApiException invalid(String field, String reason, String message) {
        return new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                List.of(new ApiException.FieldError(field, reason, message)));
    }
}
