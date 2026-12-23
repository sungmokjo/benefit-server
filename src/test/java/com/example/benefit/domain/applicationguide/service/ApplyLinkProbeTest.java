package com.example.benefit.domain.applicationguide.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** localhost만 허용 도메인으로 두고, 같은 PC의 127.0.0.1을 허용하지 않은 내부 주소로 쓴다. */
class ApplyLinkProbeTest {

    private static final ApplicationGuideProperties PROPERTIES = new ApplicationGuideProperties(List.of("localhost"),
            new ApplicationGuideProperties.LinkHealthCheck(true, "0 0 4 * * MON", Duration.ofSeconds(5)));

    private final ApplyLinkProbe probe = new ApplyLinkProbe(PROPERTIES, new OfficialSiteDomainPolicy(PROPERTIES));
    private final AtomicInteger internalRequests = new AtomicInteger();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("localhost"), 0), 0);
        respond("/ok", 200, null);
        respond("/missing", 404, null);
        respond("/moved-to-ok", 302, "/ok");
        respond("/moved-to-missing", 302, "/missing");
        respond("/loop", 302, "/loop");
        respond("/moved-to-internal", 302, "http://127.0.0.1:" + server.getAddress().getPort() + "/internal");
        server.createContext("/internal", exchange -> {
            internalRequests.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.createContext("/get-only", exchange -> {
            exchange.sendResponseHeaders(exchange.getRequestMethod().equals("GET") ? 200 : 405, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void 접속되면_true이고_HEAD를_막는_사이트는_GET으로_다시_본다() {
        assertThat(probe.isReachable(url("/ok"))).isTrue();
        assertThat(probe.isReachable(url("/get-only"))).isTrue();
        assertThat(probe.isReachable(url("/missing"))).isFalse();
        assertThat(probe.isReachable("http://localhost:1/closed")).isFalse();
    }

    @Test
    void 허용_도메인_안에서만_넘긴_주소를_따라간다() {
        assertThat(probe.isReachable(url("/moved-to-ok"))).isTrue();
        assertThat(probe.isReachable(url("/moved-to-missing"))).isFalse();
        assertThat(probe.isReachable(url("/loop"))).isFalse();
        assertThat(probe.isReachable(url("/moved-to-internal"))).isTrue();
        assertThat(internalRequests).hasValue(0);
    }

    private String url(String path) {
        return "http://localhost:" + server.getAddress().getPort() + path;
    }

    private void respond(String path, int status, String location) {
        server.createContext(path, exchange -> {
            if (location != null) {
                exchange.getResponseHeaders().add("Location", location);
            }
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
    }
}
