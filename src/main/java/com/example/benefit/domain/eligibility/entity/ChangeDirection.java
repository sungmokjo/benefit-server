package com.example.benefit.domain.eligibility.entity;

import com.example.benefit.common.enums.MatchStatus;

/** 판정이 바뀐 방향(마이페이지 '최근 판정이 바뀐 정책'). */
public enum ChangeDirection {

    /** 신청 가능성 높음이 됐다 — "새로 맞아요". */
    NEWLY_MATCHED,
    /** 해당하지 않음이 됐다 — "더 이상 맞지 않아요". */
    NO_LONGER_MATCHED,
    /** 그 밖의 변화(신청 기간 종료, 확인 필요로 바뀜 등). */
    OTHER;

    /** from과 to가 다를 때만 부른다. */
    public static ChangeDirection of(MatchStatus to) {
        if (to == MatchStatus.LIKELY) {
            return NEWLY_MATCHED;
        }
        if (to == MatchStatus.NOT_ELIGIBLE) {
            return NO_LONGER_MATCHED;
        }
        return OTHER;
    }
}
