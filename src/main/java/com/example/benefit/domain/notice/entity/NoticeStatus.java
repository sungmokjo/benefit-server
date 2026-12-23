package com.example.benefit.domain.notice.entity;

/** 공지 상태. 게시 중(PUBLISHED)인 공지만 회원에게 보인다. */
public enum NoticeStatus {
    /** 임시 저장 */
    DRAFT,
    /** 예약 */
    SCHEDULED,
    /** 게시 중 */
    PUBLISHED,
    /** 숨김 */
    HIDDEN;

    /** API-135에서 바꿀 수 있는 상태인지. */
    public boolean canChangeTo(NoticeStatus next) {
        return switch (this) {
            case DRAFT -> next == SCHEDULED || next == PUBLISHED;
            case SCHEDULED -> next == DRAFT || next == PUBLISHED;
            case PUBLISHED -> next == HIDDEN;
            case HIDDEN -> next == PUBLISHED;
        };
    }
}
