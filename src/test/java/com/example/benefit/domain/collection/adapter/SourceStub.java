package com.example.benefit.domain.collection.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.collection.service.CollectionProperties;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** 원천 API를 흉내 내는 서버와 어댑터 공용 준비물. 오늘은 2026-12-17 10:00(한국 시간). */
final class SourceStub {

    /** +, /, =가 든 Decoding 키(주소에서는 %2B, %2F, %3D로 바뀐다) */
    static final String KEY = "abc+def/ghi==";
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-17T01:00:00Z"), ZoneId.of("Asia/Seoul"));
    static final JsonMapper JSON = JsonMapper.builder().build();

    final MockRestServiceServer server;
    final SourceHttp http;

    SourceStub() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(false).build();
        http = new SourceHttp(builder.build());
    }

    static SourceSettings settings(String baseUrl, int pageSize, int dailyCallLimit) {
        return SourceSettings.of(new CollectionProperties.Source(KEY, null, pageSize, dailyCallLimit, null), baseUrl, pageSize,
                dailyCallLimit);
    }

    /** 경로가 같고, 디코딩한 쿼리에 주어진 조각이 모두 있다. */
    static RequestMatcher get(String path, String... queryParts) {
        return request -> {
            assertThat(request.getURI().getPath()).isEqualTo(path);
            if (queryParts.length > 0) {
                String query = URLDecoder.decode(request.getURI().getRawQuery(), StandardCharsets.UTF_8);
                assertThat(query).contains(queryParts);
            }
        };
    }
}
