package com.example.benefit.domain.collection.adapter;

import com.example.benefit.domain.collection.repository.LastCollected;
import com.example.benefit.domain.collection.repository.PolicyRawRepository;
import com.example.benefit.domain.collection.service.CollectionProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * 원천 어댑터(DAT-01). 모두 빈으로 만들지만 인증키가 없는 원천은 꺼져 있어(enabled false) 수집 대상에서 빠진다.
 */
@Configuration
class CollectionAdapterConfig {

    @Bean
    SourceHttp sourceHttp(CollectionProperties properties) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(properties.http().connectTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(client);
        requestFactory.setReadTimeout(properties.http().readTimeout());
        return new SourceHttp(RestClient.builder().requestFactory(requestFactory).build());
    }

    @Bean
    CollectedHistory collectedHistory(PolicyRawRepository rawRepository) {
        return source -> rawRepository.findLastCollected(source).stream()
                .collect(Collectors.toMap(LastCollected::sourceId, last -> last.collectedAt().toLocalDate(),
                        (a, b) -> a.isAfter(b) ? a : b));
    }

    @Bean
    Gov24Adapter gov24Adapter(CollectionProperties properties, SourceHttp http, JsonMapper jsonMapper, Clock clock) {
        return new Gov24Adapter(SourceSettings.of(properties.sources().gov24(), AbstractOdcloudAdapter.DEFAULT_BASE_URL,
                AbstractOdcloudAdapter.DEFAULT_PAGE_SIZE, Gov24Adapter.DEFAULT_DAILY_LIMIT), http, jsonMapper, clock);
    }

    @Bean
    BokjiroCentralAdapter bokjiroCentralAdapter(CollectionProperties properties, SourceHttp http, JsonMapper jsonMapper,
                                                Clock clock, CollectedHistory history) {
        return new BokjiroCentralAdapter(SourceSettings.of(properties.sources().bokjiroCentral(),
                BokjiroCentralAdapter.DEFAULT_BASE_URL, AbstractBokjiroAdapter.DEFAULT_PAGE_SIZE,
                BokjiroCentralAdapter.DEFAULT_DAILY_LIMIT), http, jsonMapper, clock, history);
    }

    @Bean
    BokjiroLocalAdapter bokjiroLocalAdapter(CollectionProperties properties, SourceHttp http, JsonMapper jsonMapper,
                                            Clock clock, CollectedHistory history) {
        return new BokjiroLocalAdapter(SourceSettings.of(properties.sources().bokjiroLocal(),
                BokjiroLocalAdapter.DEFAULT_BASE_URL, AbstractBokjiroAdapter.DEFAULT_PAGE_SIZE,
                BokjiroLocalAdapter.DEFAULT_DAILY_LIMIT), http, jsonMapper, clock, history);
    }

    @Bean
    YouthCenterAdapter youthCenterAdapter(CollectionProperties properties, SourceHttp http, JsonMapper jsonMapper,
                                          Clock clock) {
        return new YouthCenterAdapter(SourceSettings.of(properties.sources().youthCenter(),
                YouthCenterAdapter.DEFAULT_BASE_URL, YouthCenterAdapter.DEFAULT_PAGE_SIZE,
                YouthCenterAdapter.DEFAULT_DAILY_LIMIT), http, jsonMapper, clock);
    }

    @Bean
    KosafAdapter kosafAdapter(CollectionProperties properties, SourceHttp http, JsonMapper jsonMapper, Clock clock) {
        return new KosafAdapter(SourceSettings.of(properties.sources().kosaf(), AbstractOdcloudAdapter.DEFAULT_BASE_URL,
                AbstractOdcloudAdapter.DEFAULT_PAGE_SIZE, KosafAdapter.DEFAULT_DAILY_LIMIT),
                URI.create(KosafAdapter.DEFAULT_DOCS_URL), http, jsonMapper, clock);
    }
}
