package com.example.benefit.privacy;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.privacy.dto.PrivacyOverview;
import com.example.benefit.privacy.dto.ProfileItemDeleteResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개인정보 열람·항목 삭제 API (PRF-02, S12, 회원) / 담당: 이다원.
 * API-022 GET /privacy, API-025 DELETE /profile/items/{itemKey} (모두 /api/v1/me 아래).
 */
@RestController
@RequestMapping("/api/v1/me")
public class PrivacyAccessController {

    private final PrivacyAccessService privacyAccessService;

    public PrivacyAccessController(PrivacyAccessService privacyAccessService) {
        this.privacyAccessService = privacyAccessService;
    }

    /** API-022: 개인정보 열람. */
    @GetMapping("/privacy")
    public ApiResponse<PrivacyOverview> overview() {
        return ApiResponse.of(privacyAccessService.overview(CurrentMember.id()));
    }

    /** API-025: 개인정보 항목 삭제. */
    @DeleteMapping("/profile/items/{itemKey}")
    public ApiResponse<ProfileItemDeleteResponse> deleteItem(@PathVariable String itemKey) {
        return ApiResponse.of(privacyAccessService.deleteItem(CurrentMember.id(), itemKey));
    }
}
