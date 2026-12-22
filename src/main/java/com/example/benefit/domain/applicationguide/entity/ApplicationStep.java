package com.example.benefit.domain.applicationguide.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * 신청 단계 한 줄. 순서는 신청 안내의 목록 순서(step_order)다.
 *
 * @param title       단계 이름(화면의 굵은 글씨, "장학금 신청")
 * @param description 보조 설명("1.7(목) 18:00까지"). 없으면 null
 */
@Embeddable
public record ApplicationStep(@Column(name = "content") String title, String description, String sourceUrl) {
}
