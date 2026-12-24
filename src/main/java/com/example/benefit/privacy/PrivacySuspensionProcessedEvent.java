package com.example.benefit.privacy;

/** 운영자가 처리 정지 요청을 처리했다. result는 COMPLETED 또는 REJECTED. */
public record PrivacySuspensionProcessedEvent(Long memberId, Long requestId, SuspensionRequestStatus result) {
}
