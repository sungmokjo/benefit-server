package com.example.benefit.common.crypto;

import com.example.benefit.onboarding.OnboardingAnswersCodec;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 회원의 상황을 알 수 있는 글(판정 근거 문장 등)을 암호화해 저장한다. 화면이 "소득·재산 정보는 암호화해 저장"한다고
 * 안내하므로 입력값으로 만든 문장도 평문으로 남기지 않는다. 상황 입력 답과 같은 방식·키({@link OnboardingAnswersCodec})를 쓴다.
 *
 * <p>암호문 앞에는 {@code enc:}를 붙인다. 붙어 있지 않으면 암호화하기 전에 저장된 값이라 그대로 읽는다.
 */
@Component
@Converter
@RequiredArgsConstructor
public class EncryptedTextConverter implements AttributeConverter<String, String> {

    static final String PREFIX = "enc:";
    private static final String TEXT = "text";

    private final OnboardingAnswersCodec codec;

    @Override
    public String convertToDatabaseColumn(String text) {
        return text == null ? null : PREFIX + codec.encrypt(Map.of(TEXT, text));
    }

    @Override
    public String convertToEntityAttribute(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) {
            return stored;
        }
        return (String) codec.decrypt(stored.substring(PREFIX.length())).get(TEXT);
    }
}
