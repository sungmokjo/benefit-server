package com.example.benefit.domain.applicationguide.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * 신청 링크로 노출해도 되는 공식 도메인인지 판단한다. 허용 도메인과 같거나 그 하위 도메인이면 허용.
 */
@Component
public class OfficialSiteDomainPolicy {

    private final List<String> allowedDomains;

    public OfficialSiteDomainPolicy(ApplicationGuideProperties properties) {
        this.allowedDomains = properties.allowedDomains().stream()
                .map(domain -> domain.strip().toLowerCase(Locale.ROOT))
                .map(domain -> domain.startsWith(".") ? domain.substring(1) : domain)
                .filter(domain -> !domain.isEmpty())
                .toList();
    }

    public boolean isAllowed(String url) {
        String host = httpHostOf(url);
        if (host == null) {
            return false;
        }
        return allowedDomains.stream().anyMatch(domain -> host.equals(domain) || host.endsWith("." + domain));
    }

    /** http(s) 주소의 호스트(소문자). 주소가 아니면 null. */
    static String httpHostOf(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(url.strip());
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) {
                return null;
            }
            return uri.getHost() == null ? null : uri.getHost().toLowerCase(Locale.ROOT);
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
