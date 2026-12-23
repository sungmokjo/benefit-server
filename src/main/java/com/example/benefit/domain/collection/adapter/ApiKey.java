package com.example.benefit.domain.collection.adapter;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriUtils;

/**
 * 원천 인증키. 공공데이터포털의 Encoding 키(%가 든 것)를 넣어도 한 번 풀어 Decoding 키로 쓴다(두 번 인코딩되지 않게).
 * 키가 주소(쿼리)에 실리는 원천이 있어 오류 글에서는 지운다(collection_runs·로그에 남지 않게). toString은 키를 드러내지 않는다.
 */
public final class ApiKey {

    private static final String MASK = "****";

    private final String value;

    private ApiKey(String value) {
        this.value = value;
    }

    public static ApiKey of(String configured) {
        if (!StringUtils.hasText(configured)) {
            return new ApiKey(null);
        }
        String key = configured.strip();
        if (key.contains("%")) {
            key = URLDecoder.decode(key, StandardCharsets.UTF_8);
        }
        return new ApiKey(key);
    }

    public boolean present() {
        return value != null;
    }

    public String value() {
        if (value == null) {
            throw new IllegalStateException("원천 인증키가 설정되지 않았어요");
        }
        return value;
    }

    /** 글에 든 키(그대로·URL 인코딩한 꼴)를 가린다. */
    public String scrub(String text) {
        if (text == null || value == null) {
            return text;
        }
        return text.replace(UriUtils.encode(value, StandardCharsets.UTF_8), MASK)
                .replace(URLEncoder.encode(value, StandardCharsets.UTF_8), MASK)
                .replace(value, MASK);
    }

    @Override
    public String toString() {
        return present() ? "ApiKey[" + MASK + "]" : "ApiKey[none]";
    }
}
