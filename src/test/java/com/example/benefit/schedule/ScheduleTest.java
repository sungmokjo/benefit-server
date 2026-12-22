package com.example.benefit.schedule;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.application.ApplicationRepository;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.schedule.dto.ScheduleResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 신청 일정(캘린더, API-051): 관심·신청 중 정책의 시작·마감, 상시·기간 미정 정책, 기간 검증.
 */
@SpringBootTest
@Transactional
class ScheduleTest {

    private static final long MEMBER = 11L;
    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2027, 1, 31);

    @Autowired ScheduleService scheduleService;
    @Autowired FavoriteService favoriteService;
    @Autowired ApplicationRepository applicationRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void collects_favorite_and_in_progress_application_schedules() {
        insertPolicy(1L, "교통비", LocalDateTime.of(2026, 12, 1, 9, 0), LocalDateTime.of(2026, 12, 22, 18, 0), false, null);
        insertPolicy(2L, "국가장학금", LocalDateTime.of(2026, 11, 24, 9, 0), LocalDateTime.of(2027, 1, 7, 18, 0), false, null);
        insertPolicy(3L, "월세 지원", null, null, true, "상시 접수 (예산 소진 시 마감)");
        insertPolicy(4L, "기간 미정", null, null, false, null);
        insertPolicy(5L, "끝난 신청", null, LocalDateTime.of(2027, 1, 20, 18, 0), false, null);
        insertPolicy(6L, "범위 밖", LocalDateTime.of(2027, 3, 1, 9, 0), LocalDateTime.of(2027, 3, 31, 18, 0), false, null);
        favoriteService.save(MEMBER, 1L);
        favoriteService.save(MEMBER, 3L);
        favoriteService.save(MEMBER, 6L);
        applicationRepository.save(ApplicationEntity.create(MEMBER, 2L, ApplicationStatus.PREPARING, null, null));
        applicationRepository.save(ApplicationEntity.create(MEMBER, 1L, ApplicationStatus.APPLIED, null, null));
        applicationRepository.save(ApplicationEntity.create(MEMBER, 4L, ApplicationStatus.UNDER_REVIEW, null, null));
        applicationRepository.save(ApplicationEntity.create(MEMBER, 5L, ApplicationStatus.PAID, null, null));

        ScheduleResponse res = scheduleService.schedules(MEMBER, FROM, TO, Set.of());

        assertThat(res.events())
                .extracting(ScheduleResponse.Event::date, ScheduleResponse.Event::time, ScheduleResponse.Event::type,
                        ScheduleResponse.Event::policyId)
                .containsExactly(
                        tuple(LocalDate.of(2026, 12, 1), "09:00", ScheduleEventType.APPLY_START, 1L),
                        tuple(LocalDate.of(2026, 12, 22), "18:00", ScheduleEventType.APPLY_END, 1L),
                        tuple(LocalDate.of(2027, 1, 7), "18:00", ScheduleEventType.APPLY_END, 2L));
        assertThat(res.events().get(0).label()).isEqualTo("신청 시작");
        assertThat(res.events().get(2).policyName()).isEqualTo("국가장학금");
        assertThat(res.unknownSchedules())
                .extracting(ScheduleResponse.UnknownSchedule::policyId, ScheduleResponse.UnknownSchedule::text)
                .containsExactly(tuple(3L, "상시 접수 (예산 소진 시 마감)"), tuple(4L, "공식 일정 확인 필요"));
    }

    @Test
    void include_limits_sources() {
        insertPolicy(1L, "관심", null, LocalDateTime.of(2026, 12, 10, 18, 0), false, null);
        insertPolicy(2L, "신청", null, LocalDateTime.of(2026, 12, 11, 18, 0), false, null);
        favoriteService.save(MEMBER, 1L);
        applicationRepository.save(ApplicationEntity.create(MEMBER, 2L, ApplicationStatus.PREPARING, null, null));

        assertThat(scheduleService.schedules(MEMBER, FROM, TO, EnumSet.of(ScheduleInclude.FAVORITES)).events())
                .extracting(ScheduleResponse.Event::policyId).containsExactly(1L);
        assertThat(scheduleService.schedules(MEMBER, FROM, TO, EnumSet.of(ScheduleInclude.APPLICATIONS)).events())
                .extracting(ScheduleResponse.Event::policyId).containsExactly(2L);
        assertThat(scheduleService.schedules(99L, FROM, TO, Set.of()).events()).isEmpty();
    }

    @Test
    void validates_range_and_include() {
        assertInvalid(() -> scheduleService.schedules(MEMBER, null, TO, Set.of()));
        assertInvalid(() -> scheduleService.schedules(MEMBER, TO, FROM, Set.of()));
        assertInvalid(() -> scheduleService.schedules(MEMBER, FROM, FROM.plusDays(93), Set.of()));
        assertThat(scheduleService.schedules(MEMBER, FROM, FROM.plusDays(92), Set.of()).events()).isEmpty();

        assertThat(ScheduleController.parseInclude(" favorites , ")).containsExactly(ScheduleInclude.FAVORITES);
        assertThat(ScheduleController.parseInclude(null)).isEmpty();
        assertInvalid(() -> ScheduleController.parseInclude("FAVORITES,ETC"));
    }

    private static void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
    }

    private void insertPolicy(long id, String name, LocalDateTime start, LocalDateTime end, boolean alwaysOpen,
                              String periodText) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_start_at, apply_end_at, apply_always_open, apply_period_text,
                                      amount_exact, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, FALSE, ?)
                """, id, name, start, end, alwaysOpen, periodText, LocalDateTime.now());
    }
}
