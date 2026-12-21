package com.example.benefit.domain.eligibility.service;

/** 판정 작업이 만들어졌다. 커밋 후 별도 스레드에서 실행한다. */
public record EligibilityJobRequestedEvent(String jobId) {
}
