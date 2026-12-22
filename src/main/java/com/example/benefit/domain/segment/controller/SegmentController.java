package com.example.benefit.domain.segment.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMemberId;
import com.example.benefit.domain.segment.dto.SegmentResponse;
import com.example.benefit.domain.segment.service.SegmentService;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "생활 상황 분류", description = "내 정보로 나눈 생활 상황(대학생·청년 등)")
@RestController
@RequiredArgsConstructor
public class SegmentController {

    private final SegmentService segmentService;

    /** API-027 생활 상황 분류 결과 (회원) */
    @GetMapping("/api/v1/me/segments")
    public ApiResponse<SegmentResponse> segments(@CurrentMemberId Long memberId) {
        return ApiResponse.of(segmentService.segments(memberId));
    }
}
