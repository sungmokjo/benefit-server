package com.example.benefit.domain.collection.adapter;

import com.example.benefit.domain.collection.adapter.SourceTexts.ApplyPeriod;
import com.example.benefit.domain.collection.entity.CollectionSource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 저장된 신청 기간 글(policies.apply_period_text)을 원천의 규칙으로 다시 읽는다. 글을 다듬는 규칙이 바뀌면(PolicyTexts) 전에는 읽지 못한
 * 날짜를 읽을 수 있기 때문이다({@code 2026.12.01 &sim; 2026.12.31}). 같은 글을 새로 수집했을 때와 같은 값이 나온다.
 */
public final class StoredApplyPeriods {

    private StoredApplyPeriods() {
    }

    /** @param text 날짜로 다 옮기고 남는 말이 없으면 null */
    public record Period(LocalDateTime start, LocalDateTime end, boolean alwaysOpen, String text) {
    }

    /**
     * @param text 지금 규칙으로 다듬은 글
     * @return 신청 기간 글에서 날짜를 읽지 않는 원천(복지로, 운영자 직접 입력)이면 empty. 저장된 날짜를 그대로 둔다
     */
    public static Optional<Period> read(CollectionSource source, String text, LocalDate today) {
        ApplyPeriod period = switch (source) {
            case GOV24 -> SourceTexts.applyPeriod(text);
            case YOUTH_CENTER -> YouthCenterAdapter.period(null, text, today);
            case KOSAF -> kosaf(text);
            case BOKJIRO_CENTRAL, BOKJIRO_LOCAL, MANUAL -> null;
        };
        return Optional.ofNullable(period).map(p -> new Period(p.start(), p.end(), p.alwaysOpen(), p.text()));
    }

    /** 시작일과 종료일 칸을 이어 둔 글. 한쪽만 있으면 어느 쪽인지 모르니 글로 둔다. */
    private static ApplyPeriod kosaf(String text) {
        String[] parts = text == null ? new String[0] : text.split(KosafAdapter.PERIOD_SEPARATOR);
        return parts.length == 2 ? KosafAdapter.period(parts[0], parts[1]) : ApplyPeriod.textOnly(text);
    }
}
