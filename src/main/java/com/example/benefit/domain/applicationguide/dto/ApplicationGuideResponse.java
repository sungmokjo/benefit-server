package com.example.benefit.domain.applicationguide.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-041 신청 방법 안내.
 *
 * @param rawApplyMethod 검수본이 없을 때만 원문 신청 방법
 * @param generalOrderExample 정책별 절차가 없을 때만 '일반적인 순서 예시'
 * @param notice 원문에도 신청 방법이 없으면 "공식 공고 확인 필요"
 */
public record ApplicationGuideResponse(
        Long policyId,
        Boolean onlineAvailable,
        Boolean offlineAvailable,
        OfficialSite officialSite,
        Agency agency,
        List<Schedule> schedules,
        Steps steps,
        String rawApplyMethod,
        List<String> afterApply,
        GeneralOrderExample generalOrderExample,
        String notice
) {

    /**
     * @param healthy 주 1회 헬스체크 결과. 아직 확인 전이면 null
     * @param fallbackUrl 링크를 쓸 수 없을 때(healthy=false) 대신 연결할 기관 메인 페이지
     */
    public record OfficialSite(String url, boolean allowed, Boolean healthy, OffsetDateTime lastCheckedAt,
                               String fallbackUrl) {
    }

    public record Agency(String name, String contact, String address, boolean byUserRegion) {
    }

    /**
     * @param text '상시 신청', '예산 소진 시까지'처럼 날짜로 바꿀 수 없는 원문
     */
    public record Schedule(String type, String label, OffsetDateTime start, OffsetDateTime end, String text,
                           String sourceUrl) {
    }

    public record Steps(boolean verified, List<Step> items) {
    }

    public record Step(int no, String text, String sourceUrl) {
    }

    public record GeneralOrderExample(@JsonProperty("isExample") boolean isExample, List<String> steps) {

        public static final GeneralOrderExample DEFAULT = new GeneralOrderExample(true,
                List.of("공식 사이트 접속", "본인 인증", "신청서 작성", "서류 첨부", "제출", "결과 확인"));
    }
}
