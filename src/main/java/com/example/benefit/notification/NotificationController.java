package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.notification.dto.NotificationInbox;
import com.example.benefit.notification.dto.NotificationReadRequest;
import com.example.benefit.notification.dto.NotificationReadResponse;
import com.example.benefit.notification.dto.NotificationSettings;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import com.example.benefit.notification.dto.PushDeviceRequest;
import com.example.benefit.notification.dto.PushDeviceResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 알림 API (NTF-01~03, S10·S11, 회원) / 담당: 이다원.
 * API-052 GET·053 PUT /notification-settings, API-054 GET /notifications,
 * API-055 PATCH /notifications/read, API-056 POST /push-devices (모두 /api/v1/me 아래).
 */
@RestController
@RequestMapping("/api/v1/me")
public class NotificationController {

    private final NotificationSettingService settingService;
    private final NotificationService notificationService;

    public NotificationController(NotificationSettingService settingService, NotificationService notificationService) {
        this.settingService = settingService;
        this.notificationService = notificationService;
    }

    /** API-052: 알림 설정 조회. */
    @GetMapping("/notification-settings")
    public ApiResponse<NotificationSettings> settings() {
        return ApiResponse.of(settingService.get(CurrentMember.id()));
    }

    /** API-053: 알림 설정 변경(통째로 저장). */
    @PutMapping("/notification-settings")
    public ApiResponse<NotificationSettings> updateSettings(
            @Valid @RequestBody NotificationSettingsUpdateRequest request) {
        return ApiResponse.of(settingService.update(CurrentMember.id(), request));
    }

    /** API-054: 알림함. type(NotificationType), unreadOnly, page(0부터), size(기본 20·최대 50). */
    @GetMapping("/notifications")
    public ApiResponse<NotificationInbox> inbox(@RequestParam(required = false) NotificationType type,
                                                @RequestParam(defaultValue = "false") boolean unreadOnly,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        NotificationService.InboxPage result =
                notificationService.inbox(CurrentMember.id(), type, unreadOnly, page, size);
        return ApiResponse.of(result.inbox(), result.meta());
    }

    /** API-055: 알림 읽음 처리. */
    @PatchMapping("/notifications/read")
    public ApiResponse<NotificationReadResponse> markRead(@RequestBody NotificationReadRequest request) {
        return ApiResponse.of(notificationService.markRead(CurrentMember.id(), request));
    }

    /** API-056: 푸시 기기 등록(같은 토큰이면 갱신). */
    @PostMapping("/push-devices")
    public ResponseEntity<ApiResponse<PushDeviceResponse>> registerDevice(@Valid @RequestBody PushDeviceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.of(notificationService.registerDevice(CurrentMember.id(), request)));
    }
}
