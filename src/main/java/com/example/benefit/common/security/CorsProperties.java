package com.example.benefit.common.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 브라우저에서 이 API를 직접 불러도 되는 프론트엔드 주소.
 *
 * @param allowedOrigins 경로 없이 https://주소까지만. 비우면 다른 주소에서 온 브라우저 요청을 모두 막는다
 */
@ConfigurationProperties("benefit.cors")
public record CorsProperties(@DefaultValue List<String> allowedOrigins) {

    public CorsProperties {
        // 주소 끝에 '/'가 붙으면 브라우저가 보내는 Origin과 달라 모두 막히므로 뗀다
        allowedOrigins = allowedOrigins.stream()
                .map(origin -> origin.strip().replaceAll("/+$", ""))
                .filter(origin -> !origin.isEmpty())
                .toList();
    }
}
