package com.example.benefit.domain.consent.service;

import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.domain.profile.service.ProfileAttributes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 동의한 항목만 담은 회원 상황 정보. 민감정보 동의가 없거나(철회 포함) 동의한 문구에 없는 항목이면 입력해 둔 장애 등의 값이 남아 있어도 빼고 준다
 * (화면 안내: "민감정보는 동의한 경우에만 써요"). 판정·서류 안내처럼 회원 정보를 쓰는 기능은 이걸로 읽는다.
 */
@Component
@RequiredArgsConstructor
public class ConsentedProfileReader {

    private final MemberProfileReader memberProfileReader;
    private final ConsentService consentService;

    public Optional<MemberProfile> read(Long memberId) {
        return memberProfileReader.read(memberId)
                .map(profile -> hasSensitive(profile) ? without(consentService.disabledFields(memberId), profile) : profile);
    }

    private static boolean hasSensitive(MemberProfile profile) {
        ProfileAttributes answers = new ProfileAttributes(profile.attributes());
        return ConsentService.SENSITIVE_FIELDS.keySet().stream().anyMatch(field -> answers.value(field).isPresent());
    }

    private static MemberProfile without(List<String> disabledFields, MemberProfile profile) {
        ProfileAttributes answers = new ProfileAttributes(profile.attributes());
        Map<String, Object> attributes = new HashMap<>(profile.attributes());
        // '모름'·'응답 안 함'은 남긴다. 빼면 판정이 '입력 안 함'으로 보고 다시 묻는다(ONB-04)
        attributes.keySet().removeIf(field -> disabledFields.contains(field)
                && answers.value(field).isPresent());
        return new MemberProfile(profile.sigunguCode(), attributes, profile.householdSize(), profile.monthlyIncome(),
                profile.recognizedIncome(), profile.kosafBracket());
    }
}
