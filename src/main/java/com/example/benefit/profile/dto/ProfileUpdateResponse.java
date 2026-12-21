package com.example.benefit.profile.dto;

import com.example.benefit.common.enums.Segment;

/**
 * API-019 내 정보 수정·재판정 응답.
 * 정보가 바뀌면 세그먼트 재분류 + 판정 재실행(비동기 202). 결과는 jobId로 조회.
 */
public record ProfileUpdateResponse(
        String jobId,
        Segment segment,
        String segmentLabel
) {
}
