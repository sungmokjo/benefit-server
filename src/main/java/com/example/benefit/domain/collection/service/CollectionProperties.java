package com.example.benefit.domain.collection.service;

import java.time.Duration;
import java.time.LocalDate;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.format.annotation.DateTimeFormat;

@ConfigurationProperties("benefit.collection")
public record CollectionProperties(
        @DefaultValue Schedule schedule,
        @DefaultValue Retry retry,
        /* 이보다 오래 RUNNING이면 서버가 중간에 멈춘 것으로 보고 잠금을 푼다 */
        @DefaultValue("6h") Duration staleLockAfter,
        @DefaultValue Http http,
        @DefaultValue Sources sources
) {

    /**
     * @param cron         매일 증분 수집
     * @param keyCheckCron 인증키 만료일 확인(만료 30일 전부터 운영 경보)
     */
    public record Schedule(@DefaultValue("true") boolean enabled, @DefaultValue("0 0 3 * * *") String cron,
                           @DefaultValue("0 0 9 * * *") String keyCheckCron) {
    }

    /** 원천 상태 확인 재시도. 대기 시간은 initialBackoff에서 매번 두 배. */
    public record Retry(@DefaultValue("3") int maxAttempts, @DefaultValue("1s") Duration initialBackoff) {
    }

    /** 원천 API 호출 시간 제한. */
    public record Http(@DefaultValue("5s") Duration connectTimeout, @DefaultValue("60s") Duration readTimeout) {
    }

    /** 원천별 설정. 인증키가 비어 있는 원천은 수집하지 않는다(수집 요청 시 503). */
    public record Sources(Source gov24, Source bokjiroCentral, Source bokjiroLocal, Source youthCenter, Source kosaf) {
    }

    /**
     * @param serviceKey     인증키. 공공데이터포털은 일반 인증키(Decoding, Encoding 어느 쪽이든)
     * @param baseUrl        비우면 원천별 기본 주소
     * @param pageSize       목록 한 번에 받을 건수. 비우면 원천별 기본값
     * @param dailyCallLimit 하루 호출 한도(한국 날짜 기준). 비우면 원천의 개발계정 한도
     * @param keyExpiresOn   인증키 만료일(yyyy-MM-dd, 공공데이터포털 마이페이지의 활용 기간 끝). 비우면 만료 경보를 하지 않는다
     */
    public record Source(String serviceKey, String baseUrl, Integer pageSize, Integer dailyCallLimit,
                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate keyExpiresOn) {
    }
}
