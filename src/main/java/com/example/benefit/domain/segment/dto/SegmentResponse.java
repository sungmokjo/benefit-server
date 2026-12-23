package com.example.benefit.domain.segment.dto;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.Segment;

import java.util.List;

/**
 * API-027 생활 상황 분류 결과 (SEG-01).
 *
 * @param segments         해당하는 세그먼트. 하나도 없으면 DEFAULT
 * @param tags             분류 결과 화면의 태그: 세그먼트 이름(기본 제외), 가구원 수("4인 가구"), 주거 형태("월세 거주")
 * @param undetermined     정보가 없어 판단할 수 없는 세그먼트와 빠진 필드(보완 입력 유도)
 * @param categoryPriority 홈 섹션 순서
 */
public record SegmentResponse(List<SegmentItem> segments, List<String> tags, List<UndeterminedItem> undetermined,
                              List<Category> categoryPriority, String notice) {

    public static final String NOTICE = "분류는 혜택을 보여주는 순서를 정할 때만 써요. 실제 자격은 정책마다 따로 판정해요.";

    public record SegmentItem(Segment code, String label) {

        public static SegmentItem of(Segment segment) {
            return new SegmentItem(segment, segment.label());
        }
    }

    public record UndeterminedItem(Segment code, String label, List<String> missingFields) {
    }
}
