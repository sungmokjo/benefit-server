package com.example.benefit.onboarding;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

/**
 * 온보딩 단계 응답(평문 Map)과 저장 문자열(암호문) 사이를 변환한다 (설계 5.3).
 * AES-256-GCM. 소득·재산 등 민감정보를 평문으로 저장하지 않기 위한 장치다.
 *
 * <p>저장 형식: {@code Base64(nonce(12B) ‖ ciphertext+tag)}. 값마다 랜덤 nonce를 쓴다.
 */
@Component
public class OnboardingAnswersCodec {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;      // AES-256
    private static final int NONCE_BYTES = 12;    // GCM 권장 nonce 길이
    private static final int TAG_BITS = 128;

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    // 암호화된 내부 블록 전용 JSON 매퍼. 웹 계층과 무관하므로 자체 인스턴스를 쓴다
    // (Spring Boot 4는 Jackson 3를 자동 구성해 Jackson 2 ObjectMapper 빈이 없다).
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public OnboardingAnswersCodec(@Value("${benefit.onboarding.encryption.key}") String base64Key) {
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Key);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("benefit.onboarding.encryption.key is not valid Base64", e);
        }
        if (keyBytes.length != KEY_BYTES) {
            throw new IllegalStateException(
                    "benefit.onboarding.encryption.key must decode to " + KEY_BYTES + " bytes (AES-256), got "
                            + keyBytes.length);
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    /** 평문 응답 맵을 암호화한다. null은 빈 맵으로 취급한다. */
    public String encrypt(Map<String, Object> answers) {
        Map<String, Object> value = answers == null ? Map.of() : answers;
        try {
            byte[] plaintext = objectMapper.writeValueAsBytes(value);
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            byte[] ciphertext = cipher.doFinal(plaintext);
            byte[] out = new byte[nonce.length + ciphertext.length];
            System.arraycopy(nonce, 0, out, 0, nonce.length);
            System.arraycopy(ciphertext, 0, out, nonce.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "온보딩 응답 암호화에 실패했어요");
        }
    }

    /** 저장된 암호문을 평문 응답 맵으로 복호화한다. 복호화·검증·역직렬화 실패는 서버 오류다. */
    public Map<String, Object> decrypt(String stored) {
        try {
            byte[] raw = Base64.getDecoder().decode(stored);
            byte[] nonce = new byte[NONCE_BYTES];
            System.arraycopy(raw, 0, nonce, 0, NONCE_BYTES);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            byte[] plaintext = cipher.doFinal(raw, NONCE_BYTES, raw.length - NONCE_BYTES);
            return objectMapper.readValue(plaintext, MAP_TYPE);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "온보딩 응답 복호화에 실패했어요");
        }
    }
}
