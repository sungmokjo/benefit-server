package com.example.benefit.notification.dto;

import com.example.benefit.notification.PushPlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * API-056 푸시 기기 등록 요청. platform: ANDROID / IOS / WEB
 */
public record PushDeviceRequest(
        @NotNull PushPlatform platform,
        @NotBlank @Size(max = 512) String pushToken,
        @Size(max = 30) String appVersion
) {
}
