package com.example.benefit.common.security;

import com.example.benefit.domain.auth.config.AuthProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 개발할 때만 써야 하는 설정으로 배포되는 것을 막는다.
 * 저장소가 공개돼 있어 application.yaml에 적힌 기본 키는 누구나 안다. 기본 서명 키로 떠 있으면 누구나 운영자 토큰을 만들 수 있으므로
 * 배포 서버에서 REFUSE_DEV_JWT_SECRET=true로 두면 켜지지 않는다. 나머지는 켜지되 서버 로그에 남긴다.
 */
@Slf4j
@Component
class DevSettingsGuard {

    /** application.yaml의 benefit.auth.jwt.secret 기본값은 이 말로 시작한다. */
    static final String DEV_JWT_SECRET_PREFIX = "local-dev-only";
    /** application.yaml의 benefit.onboarding.encryption.key 기본값. */
    static final String DEV_ENCRYPTION_KEY = "YmVuZWZpdC1vbmJvYXJkaW5nLWRldi1rZXktMzJieXQ=";

    DevSettingsGuard(AuthProperties authProperties,
                     @Value("${benefit.onboarding.encryption.key}") String encryptionKey,
                     @Value("${benefit.security.refuse-dev-jwt-secret:false}") boolean refuseDevJwtSecret) {
        if (authProperties.jwt().secret().startsWith(DEV_JWT_SECRET_PREFIX)) {
            if (refuseDevJwtSecret) {
                throw new IllegalStateException("JWT_SECRET이 저장소에 공개된 개발용 키예요. "
                        + "누구나 운영자 토큰을 만들 수 있으니 새 키를 .env에 넣어 주세요(만드는 법: openssl rand -base64 48)");
            }
            log.warn("저장소에 공개된 개발용 JWT 키로 켜졌어요. 배포 서버라면 JWT_SECRET을 새로 만들어 넣으세요");
        }
        if (DEV_ENCRYPTION_KEY.equals(encryptionKey)) {
            log.warn("저장소에 공개된 개발용 키로 상황 입력 답을 암호화해요. 배포 서버라면 ONBOARDING_ENC_KEY를 바꿔야 해요"
                    + "(이미 저장한 답이 있으면 새 키로 다시 암호화해야 읽을 수 있어요)");
        }
        if (authProperties.devHeaderEnabled()) {
            log.warn("X-Member-Id 헤더만으로 그 회원이 되는 개발용 로그인이 켜져 있어요. 배포 서버라면 AUTH_DEV_HEADER_ENABLED를 지우세요");
        }
    }
}
