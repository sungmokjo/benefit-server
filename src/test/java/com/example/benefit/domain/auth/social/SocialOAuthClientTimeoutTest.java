package com.example.benefit.domain.auth.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.member.entity.SocialProvider;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 소셜 서버가 답하지 않을 때 로그인이 끝없이 기다리지 않는지 확인한다. */
class SocialOAuthClientTimeoutTest {

    /** 아예 답하지 않거나, 답을 시작만 하고 멈춘다. */
    @ParameterizedTest
    @ValueSource(strings = {"", "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 100\r\n\r\n{"})
    void 답이_늦으면_한도까지만_기다리고_503을_준다(String partOfAnswer) throws IOException {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            CompletableFuture<Socket> stalled = CompletableFuture.supplyAsync(() -> answerAndStall(server, partOfAnswer));

            assertTimeoutPreemptively(Duration.ofSeconds(5), () ->
                    assertThatThrownBy(() -> new TestClient(Duration.ofMillis(300)).get(server.getLocalPort()))
                            .isInstanceOfSatisfying(ApiException.class,
                                    e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.EXTERNAL_API_FAILED)));

            stalled.join().close();
        }
    }

    private static Socket answerAndStall(ServerSocket server, String answer) {
        try {
            Socket socket = server.accept();
            socket.getOutputStream().write(answer.getBytes(StandardCharsets.US_ASCII));
            return socket;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static class TestClient extends AbstractSocialOAuthClient {

        TestClient(Duration timeout) {
            super(timeout, timeout);
        }

        void get(int port) {
            call(() -> restClient.get().uri("http://127.0.0.1:" + port).retrieve().body(JSON_MAP));
        }

        @Override
        public SocialProvider provider() {
            return SocialProvider.KAKAO;
        }

        @Override
        public SocialUserInfo fetchUser(String authorizationCode, String redirectUri, String state) {
            throw new UnsupportedOperationException();
        }
    }
}
