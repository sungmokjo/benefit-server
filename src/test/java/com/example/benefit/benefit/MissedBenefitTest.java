package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.MissedBenefitsResponse;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 놓친 혜택·모집 예정 (API-037, MIS-01). missed = 마감 지남, upcoming = 모집 예정. */
@SpringBootTest
@Transactional
class MissedBenefitTest {

    private static final long MEMBER = 91L;

    @Autowired MissedBenefitService missedBenefitService;
    @Autowired PolicyMatchRepository matchRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void splits_closed_into_missed_and_upcoming_and_ignores_the_rest() {
        LocalDate today = LocalDate.now();
        // 마감 지남 두 건 → missed, 최근 마감 순.
        insertPolicy(200L, today.minusDays(10).atTime(18, 0), null);
        saveMatch(200L, MatchStatus.CLOSED);
        insertPolicy(201L, today.minusDays(2).atTime(18, 0), null);
        saveMatch(201L, MatchStatus.CLOSED);
        // 모집 예정 → upcoming, 시작 빠른 순.
        insertPolicy(202L, today.plusDays(40).atTime(18, 0), today.plusDays(10).atTime(9, 0));
        saveMatch(202L, MatchStatus.UPCOMING);
        insertPolicy(203L, today.plusDays(50).atTime(18, 0), today.plusDays(3).atTime(9, 0));
        saveMatch(203L, MatchStatus.UPCOMING);
        // 그 밖의 상태 → 어느 쪽에도 없음.
        insertPolicy(204L, today.plusDays(20).atTime(18, 0), null);
        saveMatch(204L, MatchStatus.LIKELY);
        insertPolicy(205L, today.minusDays(1).atTime(18, 0), null);
        saveMatch(205L, MatchStatus.NOT_ELIGIBLE);

        MissedBenefitsResponse response = missedBenefitService.getMissedBenefits(MEMBER);

        assertThat(response.missed()).extracting(PolicyCard::policyId).containsExactly(201L, 200L);
        assertThat(response.upcoming()).extracting(PolicyCard::policyId).containsExactly(203L, 202L);
    }

    private void saveMatch(long policyId, MatchStatus status) {
        matchRepository.save(PolicyMatch.of(MEMBER, policyId, status, null, List.of(), 1, false,
                KstTime.now().toLocalDateTime()));
    }

    private void insertPolicy(long id, LocalDateTime applyEndAt, LocalDateTime applyStartAt) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_start_at, apply_end_at, apply_always_open, amount_exact, updated_at)
                VALUES (?, ?, ?, ?, FALSE, FALSE, ?)
                """, id, "정책" + id, applyStartAt, applyEndAt, KstTime.now().toLocalDateTime());
    }
}
