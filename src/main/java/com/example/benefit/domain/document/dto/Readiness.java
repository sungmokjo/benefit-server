package com.example.benefit.domain.document.dto;

/**
 * 서류 준비율. '내게 필요한' 서류만 세고 공무원확인 서류는 뺀다.
 *
 * @param rate 소수 첫째 자리 %(예: 33.3). 셀 서류가 없으면 null
 */
public record Readiness(int checked, int total, Double rate) {

    public static Readiness of(int checked, int total) {
        Double rate = total == 0 ? null : Math.round(checked * 1000.0 / total) / 10.0;
        return new Readiness(checked, total, rate);
    }
}
