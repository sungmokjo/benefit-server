package com.example.benefit.common.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.onboarding.OnboardingAnswersCodec;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class EncryptedTextConverterTest {

    private final EncryptedTextConverter converter = converter("test-key-0123456789-0123456789ab");

    @Test
    void 평문을_남기지_않고_저장하고_그대로_읽는다() {
        String stored = converter.convertToDatabaseColumn("기준중위소득 약 46%");

        assertThat(stored).startsWith("enc:").doesNotContain("기준중위소득");
        assertThat(converter.convertToEntityAttribute(stored)).isEqualTo("기준중위소득 약 46%");
        assertThat(converter.convertToDatabaseColumn("기준중위소득 약 46%")).as("같은 글도 매번 다르게 저장한다").isNotEqualTo(stored);
    }

    @Test
    void 비어_있으면_그대로_두고_암호화하기_전_값은_그대로_읽는다() {
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
        assertThat(converter.convertToEntityAttribute("[]")).isEqualTo("[]");
        assertThat(converter.convertToEntityAttribute(converter.convertToDatabaseColumn(""))).isEmpty();
    }

    @Test
    void 다른_키로는_읽지_못한다() {
        String stored = converter.convertToDatabaseColumn("비밀");

        assertThatThrownBy(() -> converter("other-key-123456789-0123456789ab").convertToEntityAttribute(stored))
                .isInstanceOf(ApiException.class);
    }

    private static EncryptedTextConverter converter(String key) {
        return new EncryptedTextConverter(new OnboardingAnswersCodec(Base64.getEncoder().encodeToString(key.getBytes())));
    }
}
