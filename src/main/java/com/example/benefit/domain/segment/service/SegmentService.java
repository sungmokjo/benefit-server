package com.example.benefit.domain.segment.service;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.domain.segment.dto.SegmentResponse;
import com.example.benefit.domain.segment.dto.SegmentResponse.SegmentItem;
import com.example.benefit.domain.segment.dto.SegmentResponse.UndeterminedItem;
import com.example.benefit.domain.segment.repository.SegmentCategoryRepository;
import com.example.benefit.domain.segment.service.SegmentClassifier.Classification;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 생활 상황 분류(SEG-01, API-027). 프로필이 바뀌면 조회할 때마다 다시 산출한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SegmentService {

    private final MemberProfileReader memberProfileReader;
    private final SegmentCategoryRepository categoryRepository;
    private final Clock clock;

    public SegmentResponse segments(Long memberId) {
        Map<String, Object> attributes = memberProfileReader.read(memberId).map(MemberProfile::attributes).orElse(Map.of());
        Classification classification = SegmentClassifier.classify(attributes, LocalDate.now(clock));
        return new SegmentResponse(
                classification.segments().stream().map(SegmentItem::of).toList(),
                classification.undetermined().stream()
                        .map(item -> new UndeterminedItem(item.segment(), item.segment().label(), item.missingFields()))
                        .toList(),
                categoryPriority(classification.segments()),
                SegmentResponse.NOTICE);
    }

    /** 세그먼트 순서대로 매핑된 분야를 이어 붙인다. 매핑된 분야가 없으면(DEFAULT) 기본 분야 순서. */
    private List<Category> categoryPriority(List<Segment> segments) {
        Map<Segment, List<Category>> mapping = categoryRepository.findAll();
        Set<Category> ordered = new LinkedHashSet<>();
        segments.forEach(segment -> ordered.addAll(mapping.getOrDefault(segment, List.of())));
        return ordered.isEmpty() ? Arrays.asList(Category.values()) : List.copyOf(ordered);
    }
}
