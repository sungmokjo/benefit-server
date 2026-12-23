package com.example.benefit.domain.collection.adapter;

import com.example.benefit.domain.collection.service.CollectionProperties;
import java.time.LocalDate;
import org.springframework.util.StringUtils;

/**
 * 원천 하나의 설정. 비운 값은 원천별 기본값으로 채운다.
 *
 * @param keyExpiresOn 인증키 만료일(만료 30일 전부터 운영 경보). 모르면 null
 */
public record SourceSettings(ApiKey key, String baseUrl, int pageSize, int dailyCallLimit, LocalDate keyExpiresOn) {

    public static SourceSettings of(CollectionProperties.Source configured, String defaultBaseUrl, int defaultPageSize,
                                    int defaultDailyCallLimit) {
        CollectionProperties.Source source = configured != null ? configured
                : new CollectionProperties.Source(null, null, null, null, null);
        String baseUrl = StringUtils.hasText(source.baseUrl()) ? source.baseUrl().strip() : defaultBaseUrl;
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return new SourceSettings(ApiKey.of(source.serviceKey()), baseUrl, positive(source.pageSize(), defaultPageSize),
                positive(source.dailyCallLimit(), defaultDailyCallLimit), source.keyExpiresOn());
    }

    private static int positive(Integer value, int fallback) {
        return value != null && value > 0 ? value : fallback;
    }
}
