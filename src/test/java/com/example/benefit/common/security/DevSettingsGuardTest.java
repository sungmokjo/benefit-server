package com.example.benefit.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.benefit.domain.auth.config.AuthProperties;
import java.time.Duration;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.FileSystemResource;
import org.springframework.util.PropertyPlaceholderHelper;

@ExtendWith(OutputCaptureExtension.class)
class DevSettingsGuardTest {

    private static final String DEV_JWT_SECRET = "local-dev-only-jwt-secret-change-me-0123456789";
    private static final String NEW_JWT_SECRET = "a-new-secret-made-for-the-server-0123456789";
    private static final String NEW_ENCRYPTION_KEY = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    @Test
    void 배포할_때는_저장소에_공개된_JWT_키로_켜지지_않는다() {
        assertThatThrownBy(() -> new DevSettingsGuard(auth(DEV_JWT_SECRET, false), NEW_ENCRYPTION_KEY, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void 새로_만든_키면_배포할_때도_조용히_켜진다(CapturedOutput output) {
        assertThatCode(() -> new DevSettingsGuard(auth(NEW_JWT_SECRET, false), NEW_ENCRYPTION_KEY, true)).doesNotThrowAnyException();
        assertThat(output).doesNotContain("배포 서버라면");
    }

    @Test
    void 내_컴퓨터에서는_개발용_설정으로도_켜지고_로그에_남긴다(CapturedOutput output) {
        assertThatCode(() -> new DevSettingsGuard(auth(DEV_JWT_SECRET, true), DevSettingsGuard.DEV_ENCRYPTION_KEY, false))
                .doesNotThrowAnyException();
        assertThat(output).contains("JWT_SECRET", "ONBOARDING_ENC_KEY", "AUTH_DEV_HEADER_ENABLED");
    }

    /** 기본값을 바꾸면서 여기를 같이 바꾸지 않으면 배포 서버가 공개된 키로 켜질 수 있다. */
    @Test
    void application_yaml의_기본_키를_개발용_키로_알아본다() {
        assertThat(defaultOf("benefit.auth.jwt.secret")).startsWith(DevSettingsGuard.DEV_JWT_SECRET_PREFIX);
        assertThat(defaultOf("benefit.onboarding.encryption.key")).isEqualTo(DevSettingsGuard.DEV_ENCRYPTION_KEY);
    }

    /** 환경 변수를 하나도 넣지 않았을 때의 값. */
    private static String defaultOf(String property) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new FileSystemResource("src/main/resources/application.yaml"));
        Properties properties = yaml.getObject();
        return new PropertyPlaceholderHelper("${", "}", ":", null, false).replacePlaceholders(properties.getProperty(property), name -> null);
    }

    private static AuthProperties auth(String jwtSecret, boolean devHeaderEnabled) {
        Duration ttl = Duration.ofMinutes(5);
        AuthProperties.Client noClient = new AuthProperties.Client(null, null);
        return new AuthProperties(new AuthProperties.Jwt(jwtSecret, ttl, ttl, ttl), ttl, true, devHeaderEnabled,
                new AuthProperties.Social(noClient, noClient));
    }
}
