package com.example.benefit.domain.collection.adapter;

import java.time.Clock;
import java.time.LocalDate;

/**
 * 원천별 하루 호출 한도(한국 날짜 기준, 공공데이터포털 트래픽 한도). 서버 메모리에서만 세므로 재시작하면 0부터 다시 센다
 * (그때 원천 한도를 넘으면 원천의 한도 초과 응답으로 멈춘다).
 */
public class DailyCallBudget {

    private final int limit;
    private final Clock clock;
    private LocalDate day;
    private int used;

    public DailyCallBudget(int limit, Clock clock) {
        this.limit = limit;
        this.clock = clock;
    }

    /** 한 번 쓸 수 있으면 세고 true. */
    public synchronized boolean tryTake() {
        roll();
        if (used >= limit) {
            return false;
        }
        used++;
        return true;
    }

    public synchronized int remaining() {
        roll();
        return limit - used;
    }

    public int limit() {
        return limit;
    }

    private void roll() {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            used = 0;
        }
    }
}
