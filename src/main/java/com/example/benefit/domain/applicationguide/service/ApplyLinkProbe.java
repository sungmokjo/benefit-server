package com.example.benefit.domain.applicationguide.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 신청 링크에 실제로 접속되는지 확인한다. HEAD를 막는 사이트는 GET으로 한 번 더 본다.
 */
@Component
@ConditionalOnProperty(prefix = "benefit.application-guide.link-health-check", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class ApplyLinkProbe {

    private final HttpClient httpClient;
    private final Duration timeout;

    public ApplyLinkProbe(ApplicationGuideProperties properties) {
        this.timeout = properties.linkHealthCheck().timeout();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public boolean isReachable(String url) {
        try {
            int status = send("HEAD", url);
            if (status == 405 || status == 501) {
                status = send("GET", url);
            }
            return status < 400;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private int send(String method, String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url.strip()))
                .timeout(timeout)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .header("User-Agent", "benefit-link-checker")
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
