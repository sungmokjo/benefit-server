package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse.Job;
import com.example.benefit.domain.eligibility.dto.EligibilitySummaryResponse.StaleSource;
import com.example.benefit.domain.eligibility.dto.PolicyEligibilityResponse;
import com.example.benefit.domain.eligibility.entity.EligibilityJob;
import com.example.benefit.domain.eligibility.repository.EligibilityJobRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository.MatchRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 판정 요약·진행 상태(API-028). 판정한 적이 없으면 첫 판정 작업을 시작한다. */
@Service
@RequiredArgsConstructor
public class EligibilitySummaryService {

    static final String FIRST_JUDGMENT = "FIRST_SUMMARY_VIEW";
    static final int DEADLINE_SOON_DAYS = 7;
    /**
     * 요약에 세는 상태, 화면 표시 순서. 대상 아님은 맨 뒤에 둔다
     * (맞춤 혜택 화면의 '조건이 맞지 않는 정책 N개'용).
     */
    static final List<MatchStatus> COUNTED = List.of(MatchStatus.LIKELY, MatchStatus.DUPLICATE_CHECK, MatchStatus.NEEDS_INFO,
            MatchStatus.PARTIAL, MatchStatus.UPCOMING, MatchStatus.CLOSED, MatchStatus.NOT_JUDGED, MatchStatus.NOT_ELIGIBLE);

    private final EligibilityJobRepository jobRepository;
    private final EligibilityJobService jobService;
    private final PolicyMatchRepository matchRepository;
    private final EligibilityQueryRepository queryRepository;
    private final Clock clock;

    @Transactional
    public EligibilitySummaryResponse summary(Long memberId) {
        EligibilityJob job = jobRepository.findLatest(memberId).orElseGet(() -> jobService.start(memberId, FIRST_JUDGMENT));
        List<MatchRow> rows = matchRepository.findRows(memberId);
        LocalDateTime now = LocalDateTime.now(clock);

        Map<MatchStatus, Integer> counts = new LinkedHashMap<>();
        COUNTED.forEach(status -> counts.put(status, 0));
        rows.stream().filter(row -> counts.containsKey(row.status())).forEach(row -> counts.merge(row.status(), 1, Integer::sum));

        return new EligibilitySummaryResponse(Job.of(job), rows.size(), counts, deadlineSoon(rows, now), followUpQuestions(rows),
                rows.stream().map(MatchRow::judgedAt).filter(Objects::nonNull).max(Comparator.naturalOrder())
                        .map(KoreanTime::toOffset).orElse(null),
                queryRepository.findStaleSources().stream()
                        .map(source -> new StaleSource(source.source(), KoreanTime.toOffset(source.lastSuccessAt())))
                        .toList(),
                PolicyEligibilityResponse.DISCLAIMER);
    }

    /** 아직 마감 전이고 마감일이 7일 이내인 정책(대상 아님 제외). */
    private static int deadlineSoon(List<MatchRow> rows, LocalDateTime now) {
        LocalDate lastDay = now.toLocalDate().plusDays(DEADLINE_SOON_DAYS);
        return (int) rows.stream()
                .filter(row -> row.status() != MatchStatus.NOT_ELIGIBLE && row.status() != MatchStatus.CLOSED)
                .map(MatchRow::applyEndAt)
                .filter(end -> end != null && !end.isBefore(now) && !end.toLocalDate().isAfter(lastDay))
                .count();
    }

    /** '추가 정보 확인 필요'를 만든 프로필 필드 수 — 필드 하나당 보완 질문 하나(ONB-04). */
    private static int followUpQuestions(List<MatchRow> rows) {
        return (int) rows.stream()
                .filter(row -> row.status() == MatchStatus.NEEDS_INFO)
                .flatMap(row -> row.missingFields().stream())
                .distinct()
                .count();
    }
}
