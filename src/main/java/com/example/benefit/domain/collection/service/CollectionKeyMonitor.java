package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.collection.entity.CollectionSource;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/**
 * 인증키 만료일 확인(DAT-01 예외 처리: 인증키 만료 → 운영 경보, 만료 30일 전 사전 알림). 스케줄러가 매일 부른다.
 * 만료일은 설정(benefit.collection.sources.*.key-expires-on)으로 받는다. 원천 API가 만료일을 알려 주지 않아서다.
 */
@Component
public class CollectionKeyMonitor {
    static final int WARN_DAYS = 30;

    private final List<PolicySourceAdapter> adapters;
    private final CollectionAlerts alerts;
    private final Clock clock;

    public CollectionKeyMonitor(List<PolicySourceAdapter> adapters, CollectionAlerts alerts, Clock clock) {
        this.adapters = adapters;
        this.alerts = alerts;
        this.clock = clock;
    }

    /** 켜진 원천 중 인증키 만료가 30일 이내로 남았거나 지난 것을 만료일별로 묶어 경보한다. 경보는 연장할 때까지 날마다 남는다. */
    public void checkExpiry() {
        LocalDate today = LocalDate.now(clock);
        Map<LocalDate, List<CollectionSource>> expiring = new TreeMap<>();
        for (PolicySourceAdapter adapter : adapters) {
            LocalDate expiresOn = adapter.enabled() ? adapter.keyExpiresOn() : null;
            if (expiresOn != null && ChronoUnit.DAYS.between(today, expiresOn) <= WARN_DAYS) {
                expiring.computeIfAbsent(expiresOn, date -> new ArrayList<>()).add(adapter.source());
            }
        }
        expiring.forEach((expiresOn, sources) -> alerts.keyExpiring(sources.stream().sorted().toList(), expiresOn,
                ChronoUnit.DAYS.between(today, expiresOn)));
    }
}
