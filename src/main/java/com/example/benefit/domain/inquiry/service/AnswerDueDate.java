package com.example.benefit.domain.inquiry.service;

import com.example.benefit.common.time.KstTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;

/** 문의 답변 기한: 접수한 날 다음부터 세어 평일 기준 2일째 되는 날 23:59:59. 공휴일은 빼지 않는다. */
final class AnswerDueDate {

    private static final int WEEKDAYS = 2;
    private static final LocalTime END_OF_DAY = LocalTime.of(23, 59, 59);

    private AnswerDueDate() {
    }

    static OffsetDateTime of(OffsetDateTime receivedAt) {
        LocalDate date = receivedAt.atZoneSameInstant(KstTime.ZONE).toLocalDate();
        for (int counted = 0; counted < WEEKDAYS; ) {
            date = date.plusDays(1);
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                counted++;
            }
        }
        return date.atTime(END_OF_DAY).atZone(KstTime.ZONE).toOffsetDateTime();
    }
}
