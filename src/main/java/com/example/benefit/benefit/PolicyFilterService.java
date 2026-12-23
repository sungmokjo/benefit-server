package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.PolicyFiltersResponse;
import com.example.benefit.benefit.dto.PolicyFiltersResponse.FilterOption;
import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.enums.Segment;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * 정책 필터 코드 서비스 (API-117, 혜택 탐색/검색 화면).
 * enum을 코드·라벨로 노출. 지역 필터는 /api/v1/codes/regions(API-014) 참조.
 */
@Service
public class PolicyFilterService {

    public PolicyFiltersResponse getFilters() {
        List<FilterOption> categories = Arrays.stream(Category.values())
                .map(c -> new FilterOption(c.name(), c.label())).toList();
        List<FilterOption> policyTypes = Arrays.stream(PolicyType.values())
                .map(t -> new FilterOption(t.name(), t.label())).toList();
        // DEFAULT는 세그먼트 분류가 하나도 안 걸린 회원의 폴백 값이라 '대상별' 필터에서는 뺀다(SEG-01).
        List<FilterOption> segments = Arrays.stream(Segment.values())
                .filter(s -> s != Segment.DEFAULT)
                .map(s -> new FilterOption(s.name(), s.label())).toList();
        return new PolicyFiltersResponse(categories, policyTypes, segments);
    }
}
