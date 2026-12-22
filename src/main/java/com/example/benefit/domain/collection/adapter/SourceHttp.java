package com.example.benefit.domain.collection.adapter;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import com.example.benefit.domain.collection.service.SourceKeyException;
import java.util.Map;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * 원천 API GET. 응답은 바이트로 받아 원천별로 해석한다(XML은 선언된 인코딩, JSON은 UTF-8).
 * 실패는 SourceApiException으로 바꾸며 메시지에서 인증키를 지운다. HTTP 429는 호출 한도 초과, 401·403은 인증키 거부(SourceKeyException)로 본다.
 */
public class SourceHttp {

    private static final int PREVIEW_LENGTH = 300;

    private final RestClient restClient;

    public SourceHttp(RestClient restClient) {
        this.restClient = restClient;
    }

    public byte[] get(URI uri, Map<String, String> headers, ApiKey key) {
        try {
            byte[] body = restClient.get()
                    .uri(uri)
                    .headers(h -> headers.forEach(h::set))
                    .retrieve()
                    .body(byte[].class);
            return body == null ? new byte[0] : body;
        } catch (RestClientResponseException e) {
            String message = key.scrub("HTTP " + e.getStatusCode().value() + " "
                    + preview(e.getResponseBodyAsString(StandardCharsets.UTF_8)));
            if (e.getStatusCode().value() == 429) {
                throw new CallLimitExceededException(message);
            }
            if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 403) {
                throw new SourceKeyException(message);
            }
            throw new SourceApiException(message);
        } catch (RestClientException e) {
            throw new SourceApiException(key.scrub(e.getClass().getSimpleName() + ": " + e.getMessage()));
        }
    }

    /** 오류 메시지에 붙일 응답 앞부분(한 줄로). */
    static String preview(String body) {
        if (body == null) {
            return "";
        }
        String flat = body.replaceAll("\\s+", " ").strip();
        return flat.length() > PREVIEW_LENGTH ? flat.substring(0, PREVIEW_LENGTH) + "…" : flat;
    }
}
