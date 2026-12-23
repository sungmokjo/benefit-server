package com.example.benefit.domain.applicationguide.service;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("benefit.application-guide")
public record ApplicationGuideProperties(
        @DefaultValue({"go.kr", "or.kr", "gov.kr"}) List<String> allowedDomains,
        @DefaultValue LinkHealthCheck linkHealthCheck
) {

    public record LinkHealthCheck(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("0 0 4 * * MON") String cron,
            @DefaultValue("5s") Duration timeout
    ) {
    }
}
