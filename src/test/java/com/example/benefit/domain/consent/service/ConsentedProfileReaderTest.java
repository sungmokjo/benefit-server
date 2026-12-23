package com.example.benefit.domain.consent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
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
        given(consentService.hasAgreed(MEMBER, ConsentType.SENSITIVE)).willReturn(false);

        // '응답 안 함'이 빠지면 판정이 '입력 안 함'으로 보고 같은 질문을 또 한다(ONB-04)
        assertThat(reader.read(MEMBER).orElseThrow().attributes())
                .containsOnly(Map.entry("maritalStatus", "SINGLE"), Map.entry("veteran", "DECLINED"),
                        Map.entry("multicultural", "UNKNOWN"));
    }

    @Test
    void 민감정보에_동의했으면_답을_모두_준다() {
        Map<String, Object> answers = Map.of("disability", "true", "veteran", "DECLINED");
        given(memberProfileReader.read(MEMBER)).willReturn(Optional.of(new MemberProfile("11440", answers)));
        given(consentService.hasAgreed(MEMBER, ConsentType.SENSITIVE)).willReturn(true);

        assertThat(reader.read(MEMBER).orElseThrow().attributes()).isEqualTo(answers);
    }
}
