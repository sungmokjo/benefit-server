package com.example.benefit.domain.segment.repository;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.segment.entity.SegmentCategoryPriority;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.repository.Repository;

/** 세그먼트 → 정책 분야 우선순위 매핑(운영 설정값). */
public interface SegmentCategoryRepository extends Repository<SegmentCategoryPriority, SegmentCategoryPriority.Key> {

    List<SegmentCategoryPriority> findAllByOrderBySegmentAscPriorityAsc();

    /** 세그먼트별 분야(우선순위 순). */
    default Map<Segment, List<Category>> findAll() {
        Map<Segment, List<Category>> priorities = new EnumMap<>(Segment.class);
        findAllByOrderBySegmentAscPriorityAsc().forEach(row ->
                priorities.computeIfAbsent(row.getSegment(), key -> new ArrayList<>()).add(row.getCategory()));
        return priorities;
    }
}
