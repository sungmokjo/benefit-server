package com.example.benefit.benefit;

import com.example.benefit.benefit.BenefitService.BenefitPage;
import com.example.benefit.benefit.dto.MyBenefitsQuery;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.security.CurrentMember;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 맞춤 혜택 API — 혜택 탐색(회원) / 담당: 박정혁.
 * API-034 GET /api/v1/me/benefits.
 */
@RestController
@RequestMapping("/api/v1/me/benefits")
public class BenefitController {

    private static final int MAX_SIZE = 50;

    private final BenefitService benefitService;

    public BenefitController(BenefitService benefitService) {
        this.benefitService = benefitService;
    }

    /**
     * API-034: 내 맞춤 혜택 목록. 상태·유형·분야 필터와 정렬은 모두 선택(기본 추천순). 조건이 맞지 않는 정책은 맨 뒤에 준다.
     * 일부 조건 미충족(PARTIAL)·신청 기간 종료(CLOSED)는 상태로 골랐을 때만 준다.
     */
    @GetMapping
    public ApiResponse<List<PolicyCard>> myBenefits(
            @RequestParam(required = false) MatchStatus status,
            @RequestParam(required = false) PolicyType policyType,
            @RequestParam(required = false) Category category,
            @RequestParam(defaultValue = "RECOMMENDED") BenefitSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        Long memberId = CurrentMember.id();
        MyBenefitsQuery query = new MyBenefitsQuery(status, policyType, category);
        BenefitPage result = benefitService.page(memberId, query, sort, p, s);
        return ApiResponse.of(result.items(), PageMeta.of(p, s, result.total()));
    }
}
