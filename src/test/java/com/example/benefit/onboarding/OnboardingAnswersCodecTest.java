package com.example.benefit.onboarding;

import com.example.benefit.common.error.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 온보딩 응답 암호화 코덱 (설계 5.3). 소득·재산 등 민감정보 평문 저장 금지.
 */
class OnboardingAnswersCodecTest {

    private static final String KEY = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)); // 32바이트
    private static final String OTHER_KEY = Base64.getEncoder()
            .encodeToString("ABCDEFGHIJKLMNOPABCDEFGHIJKLMNOP".getBytes(StandardCharsets.UTF_8)); // 32바이트
    private static final String SHORT_KEY = Base64.getEncoder()
            .encodeToString("short".getBytes(StandardCharsets.UTF_8)); // 5바이트

    private final OnboardingAnswersCodec codec = new OnboardingAnswersCodec(new ObjectMapper(), KEY);

    @Test
    void round_trip_preserves_values() {
        Map<String, Object> in = Map.of("regionCode", "11110", "age", 20, "agree", true, "income", "UNKNOWN");
        assertThat(codec.decrypt(codec.encrypt(in))).isEqualTo(in);
    }

    @Test
    void ciphertext_does_not_expose_plaintext() {
        String enc = codec.encrypt(Map.of("regionCode", "11110"));
        assertThat(enc).doesNotContain("11110");
    }

    @Test
    void empty_and_null_round_trip_to_empty() {
        assertThat(codec.decrypt(codec.encrypt(Map.of()))).isEmpty();
        assertThat(codec.decrypt(codec.encrypt(null))).isEmpty();
    }

    @Test
    void tampered_ciphertext_fails() {
        String enc = codec.encrypt(Map.of("regionCode", "11110"));
        byte[] raw = Base64.getDecoder().decode(enc);
        raw[raw.length - 1] ^= 0x01; // GCM 태그 변조
        String tampered = Base64.getEncoder().encodeToString(raw);
        assertThatThrownBy(() -> codec.decrypt(tampered)).isInstanceOf(ApiException.class);
    }

    @Test
    void wrong_key_fails() {
        String enc = codec.encrypt(Map.of("regionCode", "11110"));
        OnboardingAnswersCodec other = new OnboardingAnswersCodec(new ObjectMapper(), OTHER_KEY);
        assertThatThrownBy(() -> other.decrypt(enc)).isInstanceOf(ApiException.class);
    }

    @Test
    void invalid_key_length_rejected_at_construction() {
        assertThatThrownBy(() -> new OnboardingAnswersCodec(new ObjectMapper(), SHORT_KEY))
                .isInstanceOf(IllegalStateException.class);
    }
}
