package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.entity.RunMode;
import java.time.LocalDate;
import java.util.List;

/**
 * 원천별 수집 어댑터 포트. 원천 API 키·호출 방식이 정해지면 원천마다 빈으로 구현한다.
 * 구현이 없는 원천은 수집 요청 시 503 EXTERNAL_API_FAILED가 된다.
 */
public interface PolicySourceAdapter {

    CollectionSource source();

    /** 원천 API에 닿는지 확인. 실패하면 예외. */
    void healthCheck();

    /** @param since INCREMENTAL일 때 이 날짜 이후 바뀐 것. FULL이면 null */
    List<RawPolicy> fetch(RunMode mode, LocalDate since);
}
