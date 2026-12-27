package com.example.benefit.domain.auth.social;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.config.AuthProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;

@Slf4j
abstract class AbstractSocialOAuthClient implements SocialOAuthClient {

    protected static final ParameterizedTypeReference<Map<String, Object>> JSON_MAP =
            new ParameterizedTypeReference<>() {
            };

    /** 소셜 서버가 답하지 않을 때 기다리는 한도. 로그인 한 번에 두 번(토큰, 회원 정보) 부른다. */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    protected final RestClient restClient;

    protected AbstractSocialOAuthClient() {
        this(CONNECT_TIMEOUT, READ_TIMEOUT);
    }

    AbstractSocialOAuthClient(Duration connectTimeout, Duration readTimeout) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        requestFactory.setReadTimeout(readTimeout);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    protected AuthProperties.Client requireConfigured(AuthProperties.Client client) {
        if (client == null || !client.configured()) {
            log.warn("{} 소셜 로그인 설정(client-id)이 없습니다", provider());
            throw new ApiException(ErrorCode.EXTERNAL_API_FAILED);
        }
        return client;
    }

    /** 외부 호출 실패·응답 형식 오류를 503으로 바꾼다. 응답 본문은 로그에 남기지 않는다. */
    protected <T> T call(Supplier<T> supplier) {
        try {
            T result = supplier.get();
            if (result == null) {
                throw new ApiException(ErrorCode.EXTERNAL_API_FAILED);
            }
            return result;
        } catch (RestClientException | ClassCastException e) {
            log.warn("{} 소셜 서버 호출 실패: {}", provider(), e.getClass().getSimpleName());
            throw new ApiException(ErrorCode.EXTERNAL_API_FAILED);
        }
    }

    protected static String requireText(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(ErrorCode.EXTERNAL_API_FAILED);
        }
        return String.valueOf(value);
    }

    @SuppressWarnings("unchecked")
    protected static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }
}
