package com.example.benefit.domain.applicationguide.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 신청 링크에 실제로 접속되는지 확인한다. HEAD를 막는 사이트는 GET으로 한 번 더 본다.
 * 다른 주소로 넘기면 허용 도메인일 때만 따라간다(공개 사이트를 거쳐 내부 주소로 접속하게 만들지 못하게).
 */
@Component
@ConditionalOnProperty(prefix = "benefit.application-guide.link-health-check", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class ApplyLinkProbe {

    private static final int MAX_REDIRECTS = 5;

    private final OfficialSiteDomainPolicy domainPolicy;
    private final HttpClient httpClient;
    private final Duration timeout;

    public ApplyLinkProbe(ApplicationGuideProperties properties, OfficialSiteDomainPolicy domainPolicy) {
        this.domainPolicy = domainPolicy;
        this.timeout = properties.linkHealthCheck().timeout();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isReachable(String url) {
        try {
            URI uri = URI.create(url.strip());
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                HttpResponse<Void> response = send("HEAD", uri);
                if (response.statusCode() == 405 || response.statusCode() == 501) {
                    response = send("GET", uri);
                }
                Optional<String> location = response.headers().firstValue("Location");
                if (response.statusCode() / 100 != 3 || location.isEmpty()) {
                    return response.statusCode() < 400;
                }
                uri = uri.resolve(location.get());
                if (!domainPolicy.isAllowed(uri.toString())) {
                    return true;
                }
            }
            return false;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private HttpResponse<Void> send(String method, URI uri) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .header("User-Agent", "benefit-link-checker")
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }
}
