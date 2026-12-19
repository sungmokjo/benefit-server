package com.example.benefit.domain.segment.repository;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.Segment;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** 세그먼트 → 정책 분야 우선순위 매핑(운영 설정값). */
@Repository
@RequiredArgsConstructor
public class SegmentCategoryRepository {

    private final JdbcClient jdbcClient;

    public Map<Segment, List<Category>> findAll() {
        Map<Segment, List<Category>> priorities = new EnumMap<>(Segment.class);
        jdbcClient.sql("SELECT segment, category FROM segment_category_priorities ORDER BY segment, priority")
                .query((rs, rowNum) -> Map.entry(Segment.valueOf(rs.getString("segment")), Category.valueOf(rs.getString("category"))))
                .list()
                .forEach(entry -> priorities.computeIfAbsent(entry.getKey(), key -> new ArrayList<>()).add(entry.getValue()));
        return priorities;
    }
}
