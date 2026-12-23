package com.example.benefit.domain.document.dto;

import com.example.benefit.domain.document.entity.DocumentRequirement;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * API-044 서류 준비 현황.
 *
 * @param groups    정책별 묶음(마이페이지 서류 체크리스트). 서류가 등록된 정책만
 * @param items     정책 통합 목록. 공통 서류는 한 번만 보여준다
 * @param readiness 정책 통합 준비율
 */
public record MyDocumentsResponse(List<PolicyGroup> groups, List<Item> items, List<Warning> warnings, Readiness readiness) {

    /**
     * @param applyEndAt   신청 마감. 상시 신청이거나 없으면 null
     * @param daysLeft     마감일까지 남은 날짜 수(화면의 D-day, 관심 정책과 같은 계산). 마감이 없거나 마감일이 지났으면 null
     * @param deadlineSoon 마감이 7일 안이면 true
     * @param readiness    이 정책에서 '내게 필요한' 서류 준비율(공무원확인 서류 제외)
     */
    public record PolicyGroup(Long policyId, String name, OffsetDateTime applyEndAt, Long daysLeft, boolean deadlineSoon,
                              Readiness readiness, List<GroupDocument> documents) {
    }

    /**
     * @param requirementLabel 필수 / 선택 / 조건부
     * @param myNeed           내게 필요한 서류면 true(조건부 서류는 프로필과 비교한다)
     * @param description      보조 설명: 조건부 조건, 발급 유효기간, 공무원 확인·기관 확인 안내를 ' · '로 잇는다. 없으면 null
     * @param checked          이 정책에서 준비 체크했으면 true
     */
    public record GroupDocument(Long documentId, String name, DocumentRequirement requirement, String requirementLabel,
                                Boolean myNeed, boolean govCheck, String validityText, String description, String issuer,
                                String issueUrl, boolean checked) {
    }

    /**
     * @param checked 이 서류가 필요한 모든 정책에서 체크됐으면 true
     */
    public record Item(Long documentId, String name, List<PolicyEntry> policies, boolean checked, String issuer,
                       String issueUrl) {
    }

    public record PolicyEntry(Long policyId, String name, DocumentRequirement requirement, Boolean myNeed,
                              boolean govCheck, String validityText, boolean checked) {
    }

    public record Warning(Long documentId, String message) {
    }
}
