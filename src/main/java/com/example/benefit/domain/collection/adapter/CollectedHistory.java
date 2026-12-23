package com.example.benefit.domain.collection.adapter;

import com.example.benefit.domain.collection.entity.CollectionSource;
import java.time.LocalDate;
import java.util.Map;

/** 원천 정책 ID별로 새 내용을 마지막으로 쌓은 날(policy_raw 기준). 호출 한도가 작은 원천이 상세 조회 순서를 정할 때 쓴다. */
@FunctionalInterface
public interface CollectedHistory {

    Map<String, LocalDate> lastCollectedDates(CollectionSource source);
}
