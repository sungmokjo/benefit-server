package com.example.benefit.domain.segment.service;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.domain.profile.service.ProfileAttributes;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 생활 상황 분류(SEG-01, API-027). 프로필이 바뀌면 조회할 때마다 다시 산출한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SegmentService {

    /** 상황 정보의 주거 형태 항목(내 정보 조회 API-018 필드명). */
    private static final String HOUSING_TYPE = "housingType";

    /** 주거 형태 코드 → 분류 결과 화면 태그. */
    static final Map<String, String> HOUSING_TAGS = Map.of(
            "MONTHLY_RENT", "월세 거주",
            "JEONSE", "전세 거주",
            "OWNED", "자가 거주",
            "DORMITORY", "기숙사 거주",
            "RENT_FREE", "무상 거주");

    private final MemberProfileReader memberProfileReader;
    private final SegmentCategoryRepository categoryRepository;
    private final Clock clock;

    /** 대표 세그먼트 하나(분류 순서에서 첫 번째). 해당하는 것이 없으면 기본. */
    public Segment primary(Long memberId) {
        Map<String, Object> attributes = memberProfileReader.read(memberId).map(MemberProfile::attributes).orElse(Map.of());
        return SegmentClassifier.classify(attributes, LocalDate.now(clock)).segments().getFirst();
    }

    public SegmentResponse segments(Long memberId) {
        Optional<MemberProfile> profile = memberProfileReader.read(memberId);
        Map<String, Object> attributes = profile.map(MemberProfile::attributes).orElse(Map.of());
        Classification classification = SegmentClassifier.classify(attributes, LocalDate.now(clock));
        return new SegmentResponse(
                classification.segments().stream().map(SegmentItem::of).toList(),
                tags(classification.segments(), profile),
                classification.undetermined().stream()
                        .map(item -> new UndeterminedItem(item.segment(), item.segment().label(), item.missingFields()))
                        .toList(),
                categoryPriority(classification.segments()),
                SegmentResponse.NOTICE);
    }

    /** 분류 결과 화면 태그: 세그먼트 이름(기본 제외) → 가구원 수 → 주거 형태. */
    static List<String> tags(List<Segment> segments, Optional<MemberProfile> profile) {
        List<String> tags = new ArrayList<>();
        segments.stream().filter(segment -> segment != Segment.DEFAULT).map(Segment::label).forEach(tags::add);
        profile.map(MemberProfile::householdSize).filter(size -> size > 0).ifPresent(size -> tags.add(size + "인 가구"));
        profile.flatMap(found -> new ProfileAttributes(found.attributes()).text(HOUSING_TYPE))
                .map(HOUSING_TAGS::get)
                .ifPresent(tags::add);
        return List.copyOf(tags);
    }

    /** 세그먼트 순서대로 매핑된 분야를 이어 붙인다. 매핑된 분야가 없으면(DEFAULT) 기본 분야 순서. */
    private List<Category> categoryPriority(List<Segment> segments) {
        Map<Segment, List<Category>> mapping = categoryRepository.findAll();
        Set<Category> ordered = new LinkedHashSet<>();
        segments.forEach(segment -> ordered.addAll(mapping.getOrDefault(segment, List.of())));
        return ordered.isEmpty() ? Arrays.asList(Category.values()) : List.copyOf(ordered);
    }
}
