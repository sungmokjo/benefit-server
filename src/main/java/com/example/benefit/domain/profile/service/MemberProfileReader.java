package com.example.benefit.domain.profile.service;

import com.example.benefit.domain.profile.dto.MemberProfile;
import java.util.Optional;

/**
 * 회원 상황 정보 조회 포트. 상황 입력(ONB-03)·내 정보(PRF-01)를 구현하면 그쪽 저장소를 읽는 구현으로 바꾼다.
 */
public interface MemberProfileReader {

    Optional<MemberProfile> read(Long memberId);
}
