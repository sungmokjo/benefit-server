package com.example.benefit.domain.segment.entity;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.Segment;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 세그먼트 → 정책 분야 우선순위 한 줄(운영 설정값). 읽기만 한다. */
@Getter
@Entity
@Table(name = "segment_category_priorities")
@IdClass(SegmentCategoryPriority.Key.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SegmentCategoryPriority {

    @Id
    @Enumerated(EnumType.STRING)
    private Segment segment;

    @Id
    @Enumerated(EnumType.STRING)
    private Category category;

    private int priority;

    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Key implements Serializable {

        private Segment segment;

        private Category category;
    }
}
