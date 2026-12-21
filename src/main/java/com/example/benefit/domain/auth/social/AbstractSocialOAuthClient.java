package com.example.benefit.domain.auth.social;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.auth.config.AuthProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.function.Supplier;

@Slf4j
abstract class AbstractSocialOAuthClient implements SocialOAuthClient {

    protected static final ParameterizedTypeReference<Map<String, Object>> JSON_MAP =
            new ParameterizedTypeReference<>() {
            };

    protected final RestClient restClient;

    protected AbstractSocialOAuthClient() {
        this.restClient = RestClient.create();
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
