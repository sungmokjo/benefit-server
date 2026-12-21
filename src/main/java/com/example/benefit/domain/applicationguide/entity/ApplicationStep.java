package com.example.benefit.domain.applicationguide.entity;

import jakarta.persistence.Embeddable;

/** 신청 단계 한 줄. 순서는 신청 안내의 목록 순서(step_order)다. */
@Embeddable
public record ApplicationStep(String content, String sourceUrl) {
}
