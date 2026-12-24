package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;

/**
 * 화면(S10 알림 설정, S11 알림함)의 알림 분류 5개. 분류별로 켜고 끌 수 있다.
 * 서버 알림 종류(NotificationType)는 세분화돼 있고, 여기서 화면 분류로 묶는다.
 */
public enum NotificationCategory {
    APPLICATION_SCHEDULE("신청 일정"),
    EXTRA_DEADLINE("정책별 추가 마감"),
    NEW_MATCH("새 맞춤 정책"),
    POLICY_CHANGED("정책 내용 변경"),
    INQUIRY_ANSWERED("문의 답변");

    private final String label;

    NotificationCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static NotificationCategory of(NotificationType type) {
        return switch (type) {
            case APPLY_START, DEADLINE, RESULT_ANNOUNCEMENT, REAPPLY -> APPLICATION_SCHEDULE;
            case EXTRA_DEADLINE, DOCUMENT_REMINDER -> EXTRA_DEADLINE;
            case NEW_MATCH -> NEW_MATCH;
            case POLICY_CHANGED -> POLICY_CHANGED;
            // 회원이 보낸 요청에 대한 답이라 문의 답변과 함께 묶는다
            case INQUIRY_ANSWERED, PRIVACY_REQUEST_PROCESSED -> INQUIRY_ANSWERED;
        };
    }
}
