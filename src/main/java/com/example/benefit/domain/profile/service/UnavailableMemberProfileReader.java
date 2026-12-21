package com.example.benefit.domain.profile.service;

import com.example.benefit.domain.profile.dto.MemberProfile;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 상황 입력 저장소가 생기기 전까지 쓰는 기본 구현. 항상 '정보 없음'을 돌려줘
 * 조건부 서류는 '내게 필요'로, 관할 기관은 기본 기관으로, 내 소득 비율은 '소득 미입력'으로 처리된다.
 */
@Component
class UnavailableMemberProfileReader implements MemberProfileReader {

    @Override
    public Optional<MemberProfile> read(Long memberId) {
        return Optional.empty();
    }
}
