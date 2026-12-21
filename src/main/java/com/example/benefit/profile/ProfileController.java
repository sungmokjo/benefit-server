package com.example.benefit.profile;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.profile.dto.ProfileResponse;
import com.example.benefit.profile.dto.ProfileUpdateRequest;
import com.example.benefit.profile.dto.ProfileUpdateResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 정보(프로필) API — PRF-01 / 담당: 박정혁.
 * API-018 GET, API-019 PATCH (/api/v1/me/profile).
 */
@RestController
@RequestMapping("/api/v1/me/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    /** API-018: 내 정보 조회. */
    @GetMapping
    public ApiResponse<ProfileResponse> getProfile() {
        return ApiResponse.of(profileService.getProfile(CurrentMember.id()));
    }

    /** API-019: 내 정보 수정·재판정(비동기 202). */
    @PatchMapping
    public ResponseEntity<ApiResponse<ProfileUpdateResponse>> updateProfile(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ProfileUpdateRequest request) {
        ProfileUpdateResponse body = profileService.updateProfile(CurrentMember.id(), request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.of(body));
    }
}
