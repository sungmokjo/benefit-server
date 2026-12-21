package com.example.benefit.profile;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.profile.dto.ProfileResponse;
import com.example.benefit.profile.dto.ProfileUpdateRequest;
import com.example.benefit.profile.dto.ProfileUpdateResponse;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * 내 정보(프로필) 서비스 (PRF-01). 현재 스텁.
 */
@Service
public class ProfileService {

    /** API-018: 내 정보 조회. */
    public ProfileResponse getProfile(Long memberId) {
        // TODO: 회원 상황 입력 값 조회
        return new ProfileResponse(
                memberId,
                Segment.DEFAULT,
                Segment.DEFAULT.label(),
                OnboardingStatus.NOT_STARTED,
                Map.of(),
                null);
    }

    /** API-019: 내 정보 수정 → 세그먼트 재분류 + 재판정(비동기). */
    public ProfileUpdateResponse updateProfile(Long memberId, ProfileUpdateRequest request) {
        // TODO: 값 저장 후 세그먼트 재분류(SEG-01) + 판정 재요청(ELG-01)
        String jobId = "elg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Segment segment = Segment.DEFAULT;
        return new ProfileUpdateResponse(jobId, segment, segment.label());
    }
}
