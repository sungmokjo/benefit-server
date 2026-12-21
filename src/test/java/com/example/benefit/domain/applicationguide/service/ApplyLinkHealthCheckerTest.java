package com.example.benefit.domain.applicationguide.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.benefit.domain.applicationguide.entity.ApplicationGuide;
import com.example.benefit.domain.applicationguide.repository.ApplicationGuideRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ApplyLinkHealthCheckerTest {

    private static final ApplicationGuideProperties PROPERTIES = new ApplicationGuideProperties(
            List.of("go.kr", ".or.kr"),
            new ApplicationGuideProperties.LinkHealthCheck(true, "0 0 4 * * MON", Duration.ofSeconds(5)));

    private final ApplicationGuideRepository repository = mock(ApplicationGuideRepository.class);
    private final ApplyLinkProbe probe = mock(ApplyLinkProbe.class);
    private final OfficialSiteDomainPolicy domainPolicy = new OfficialSiteDomainPolicy(PROPERTIES);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-13T19:00:00Z"), ZoneId.of("Asia/Seoul"));

    @Test
    void 허용_도메인_링크만_확인해_결과를_저장한다() {
        ApplicationGuide healthy = guide(1L, "https://www.kosaf.go.kr");
        ApplicationGuide broken = guide(2L, "https://www.bokjiro.go.kr/broken");
        ApplicationGuide external = guide(3L, "https://example.com");
        given(repository.findByApplyUrlIsNotNull()).willReturn(List.of(healthy, broken, external));
        given(probe.isReachable("https://www.kosaf.go.kr")).willReturn(true);
        given(probe.isReachable("https://www.bokjiro.go.kr/broken")).willReturn(false);

        new ApplyLinkHealthChecker(repository, domainPolicy, probe, clock).checkAll();

        LocalDateTime now = LocalDateTime.of(2026, 12, 14, 4, 0);
        verify(repository).updateApplyUrlHealth(1L, true, now);
        verify(repository).updateApplyUrlHealth(2L, false, now);
        verify(repository, never()).updateApplyUrlHealth(3L, true, now);
        verify(repository, never()).updateApplyUrlHealth(3L, false, now);
        verify(probe, never()).isReachable("https://example.com");
    }

    @Test
    void 허용_도메인은_하위_도메인까지_허용하고_http_https만_받는다() {
        assertThat(domainPolicy.isAllowed("https://www.kosaf.go.kr/apply")).isTrue();
        assertThat(domainPolicy.isAllowed("http://nhis.or.kr")).isTrue();
        assertThat(domainPolicy.isAllowed("https://go.kr")).isTrue();
        assertThat(domainPolicy.isAllowed("https://fakego.kr")).isFalse();
        assertThat(domainPolicy.isAllowed("https://go.kr.example.com")).isFalse();
        assertThat(domainPolicy.isAllowed("javascript:alert(1)")).isFalse();
        assertThat(domainPolicy.isAllowed("ftp://www.gov.kr")).isFalse();
        assertThat(domainPolicy.isAllowed(null)).isFalse();
        assertThat(domainPolicy.isAllowed("not a url")).isFalse();
    }

    private static ApplicationGuide guide(Long id, String applyUrl) {
        ApplicationGuide guide = ApplicationGuide.forPolicy(id * 10);
        ReflectionTestUtils.setField(guide, "id", id);
        ReflectionTestUtils.setField(guide, "applyUrl", applyUrl);
        return guide;
    }
}
