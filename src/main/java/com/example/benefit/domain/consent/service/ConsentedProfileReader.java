package com.example.benefit.domain.consent.service;

import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 동의한 항목만 담은 회원 상황 정보. 민감정보 동의가 없으면(철회 포함) 입력해 둔 장애 등의 값이 남아 있어도 빼고 준다
 * (화면 안내: "민감정보는 동의한 경우에만 써요"). 판정·서류 안내처럼 회원 정보를 쓰는 기능은 이걸로 읽는다.
 */
@Component
@RequiredArgsConstructor
public class ConsentedProfileReader {

    private final MemberProfileReader memberProfileReader;
    private final ConsentService consentService;

    public Optional<MemberProfile> read(Long memberId) {
        return memberProfileReader.read(memberId)
                .map(profile -> hasSensitive(profile) && !consentService.hasAgreed(memberId, ConsentType.SENSITIVE)
                        ? withoutSensitive(profile) : profile);
    }

    private static boolean hasSensitive(MemberProfile profile) {
        return ConsentService.SENSITIVE_FIELDS.stream().anyMatch(profile.attributes()::containsKey);
    }

    private static MemberProfile withoutSensitive(MemberProfile profile) {
        Map<String, Object> attributes = new HashMap<>(profile.attributes());
        ConsentService.SENSITIVE_FIELDS.forEach(attributes::remove);
        return new MemberProfile(profile.sigunguCode(), attributes, profile.householdSize(), profile.monthlyIncome(),
                profile.recognizedIncome(), profile.kosafBracket());
    }
}
