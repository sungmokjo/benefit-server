package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 원천별 수집 어댑터 포트. 원천마다 빈으로 구현한다.
 * 구현이 없거나 꺼진(enabled false, 인증키 없음) 원천은 수집 요청 시 503 EXTERNAL_API_FAILED가 된다.
 */
public interface PolicySourceAdapter {

    CollectionSource source();

    /** 수집할 수 있게 설정됐는지(인증키 등). false면 어댑터가 없는 것으로 본다. */
    default boolean enabled() {
        return true;
    }

    /** 인증키 만료일. 만료 30일 전부터 운영 경보를 남긴다. 모르면 null. */
    default LocalDate keyExpiresOn() {
        return null;
    }

    /** 원천 API에 닿는지 확인. 실패하면 예외. */
    void healthCheck();

    /** @param since INCREMENTAL일 때 이 날짜 이후 바뀐 것. FULL이면 null */
    List<RawPolicy> fetch(RunMode mode, LocalDate since);

    /**
     * 수집한 응답을 하나씩 sink로 넘긴다. 응답이 큰 원천은 이걸 구현해 전부를 한꺼번에 들고 있지 않는다.
     * 수집 실행은 이 메서드를 쓴다.
     */
    default void fetch(RunMode mode, LocalDate since, Consumer<RawPolicy> sink) {
        fetch(mode, since).forEach(sink);
    }

    /**
     * 원천 응답 하나를 정책 정규화본으로 바꾼다. 정책으로 만들 수 없으면(정책명이 없는 등) empty.
     * 응답 형식이 맞지 않으면 예외(수집 실행이 건너뛰고 센다).
     */
    default Optional<PolicyDraft> normalize(RawPolicy raw) {
        return Optional.empty();
    }
}
