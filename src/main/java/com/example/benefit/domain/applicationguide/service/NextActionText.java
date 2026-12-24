package com.example.benefit.domain.applicationguide.service;

import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.service.EligibilityEngine;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** '다음 할 일' 문구. 날짜는 "1월 7일(목) 18시"처럼 쓰고, 자정·하루 끝(23:59)이면 시각을 뺀다. */
final class NextActionText {

    static final String PERIOD_UNKNOWN = "신청 기간은 공고에서 확인해 주세요";
    private static final String DUPLICATE_SUBJECT = "중복 수혜 여부";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("M월 d일(E)", Locale.KOREAN);

    private NextActionText() {
    }

    /** "1월 7일(목) 18시까지" */
    static String until(LocalDateTime at) {
        return dateTime(at) + "까지";
    }

    /** "12월 1일(화) 9시부터" */
    static String from(LocalDateTime at) {
        return dateTime(at) + "부터";
    }

    private static String dateTime(LocalDateTime at) {
        LocalTime time = at.toLocalTime();
        boolean wholeDay = time.equals(LocalTime.MIDNIGHT) || (time.getHour() == 23 && time.getMinute() == 59);
        if (wholeDay) {
            return at.format(DATE);
        }
        return at.format(DATE) + " " + time.getHour() + "시" + (time.getMinute() == 0 ? "" : " " + time.getMinute() + "분");
    }

    /**
     * 판정 상태별 한 줄. 확인할 조건이 하나면 "학자금 지원구간만 확인되면 신청할 수 있어요".
     * 신청 기간은 일정 단계가 따로 알려 주므로 조건으로 세지 않고, 그것뿐이면 공고 확인을 안내한다.
     */
    static String byStatus(Judgment judgment) {
        return switch (judgment.status()) {
            case LIKELY -> "조건을 모두 충족해요. 마감 전에 신청하세요";
            case NEEDS_INFO, NOTICE_CHECK -> {
                List<String> unknown = judgment.reasons().stream()
                        .filter(reason -> reason.result() == RuleResult.UNKNOWN)
                        .map(EligibilityReason::conditionName)
                        .filter(name -> !EligibilityEngine.PERIOD_CONDITION.equals(name))
                        .distinct()
                        .map(name -> EligibilityEngine.DUPLICATE_CONDITION.equals(name) ? DUPLICATE_SUBJECT : name)
                        .toList();
                if (unknown.isEmpty()) {
                    yield PERIOD_UNKNOWN;
                }
                yield unknown.size() == 1 ? unknown.getFirst() + "만 확인되면 신청할 수 있어요"
                        : unknown.getFirst() + " 등 " + unknown.size() + "개 조건을 확인하면 신청할 수 있어요";
            }
            case DUPLICATE_CHECK -> DUPLICATE_SUBJECT + "만 확인되면 신청할 수 있어요";
            case PARTIAL -> "맞지 않는 조건이 있어요. 공고에서 예외가 있는지 확인해 주세요";
            case UPCOMING -> "모집이 시작되면 신청할 수 있어요";
            case CLOSED -> "이번 신청 기간은 끝났어요";
            case NOT_ELIGIBLE -> "입력한 정보로는 대상이 아니에요. 조건을 다시 확인해 주세요";
            case NOT_JUDGED -> PERIOD_UNKNOWN;
        };
    }
}
