package com.example.benefit.domain.consent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ConsentedProfileReaderTest {

    private static final long MEMBER = 1L;

    private final MemberProfileReader memberProfileReader = mock(MemberProfileReader.class);
    private final ConsentService consentService = mock(ConsentService.class);
    private final ConsentedProfileReader reader = new ConsentedProfileReader(memberProfileReader, consentService);

    @Test
    void 민감정보_동의가_없으면_실제_답만_빼고_응답_안_함은_남긴다() {
        given(memberProfileReader.read(MEMBER)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("maritalStatus", "SINGLE", "disability", "true", "veteran", "DECLINED", "multicultural", "UNKNOWN"))));
        given(consentService.disabledFields(MEMBER)).willReturn(List.of("disability", "veteran", "multicultural"));

        // '응답 안 함'이 빠지면 판정이 '입력 안 함'으로 보고 같은 질문을 또 한다(ONB-04)
        assertThat(reader.read(MEMBER).orElseThrow().attributes())
                .containsOnly(Map.entry("maritalStatus", "SINGLE"), Map.entry("veteran", "DECLINED"),
                        Map.entry("multicultural", "UNKNOWN"));
    }

    /** 예전 동의 문구에 없던 항목은 새 문구에 동의해야 쓴다. */
    @Test
    void 동의한_문구에_없는_항목의_답만_뺀다() {
        given(memberProfileReader.read(MEMBER)).willReturn(Optional.of(new MemberProfile("11440",
                Map.of("disability", "true", "pregnancyStatus", "PREGNANT"))));
        given(consentService.disabledFields(MEMBER)).willReturn(List.of("pregnancyStatus"));

        assertThat(reader.read(MEMBER).orElseThrow().attributes()).containsOnly(Map.entry("disability", "true"));
    }

    @Test
    void 민감정보에_동의했으면_답을_모두_준다() {
        Map<String, Object> answers = Map.of("disability", "true", "veteran", "DECLINED");
        given(memberProfileReader.read(MEMBER)).willReturn(Optional.of(new MemberProfile("11440", answers)));
        given(consentService.disabledFields(MEMBER)).willReturn(List.of());

        assertThat(reader.read(MEMBER).orElseThrow().attributes()).isEqualTo(answers);
    }
}
