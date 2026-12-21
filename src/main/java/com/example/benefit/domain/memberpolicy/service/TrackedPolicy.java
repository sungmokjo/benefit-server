package com.example.benefit.domain.memberpolicy.service;

/** 신청 중·수령 중인 정책. */
public record TrackedPolicy(Long policyId, PolicyOrigin origin) {
}
