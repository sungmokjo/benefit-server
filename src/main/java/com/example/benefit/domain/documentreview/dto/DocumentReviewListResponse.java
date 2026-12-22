package com.example.benefit.domain.documentreview.dto;

import com.example.benefit.domain.documentreview.entity.DocumentReviewResult;
import java.util.List;

/**
 * 내 검토 목록(서류 사전 검토 화면). 보관 기간이 남은 것만, 최근에 올린 순.
 *
 * @param policyId         정책으로 거른 경우 그 정책. 거르지 않았으면 null
 * @param policyName       화면의 '(정책 이름 기준)'. 거르지 않았으면 null
 * @param missingDocuments 그 정책에서 내게 필요한 서류(필수, 내게 해당하거나 해당하는지 모르는 조건부) 중
 *                         아직 올리지 않은 것(결과는 누락). 행정정보 공동이용으로 담당 공무원이 확인하는 서류는 뺀다.
 *                         거르지 않았으면 빈 목록
 */
public record DocumentReviewListResponse(Long policyId, String policyName, List<DocumentReviewResponse> items,
                                         List<MissingDocument> missingDocuments) {

    /**
     * @param result 항상 MISSING(누락)
     * @param note   확인할 점("이 정책의 필수 서류예요 · 발급일로부터 3개월 이내 · 정부24 발급",
     *               조건부면 "조건에 따라 필요할 수 있어요 · 부모와 주민등록이 분리된 경우 · …",
     *               본인 보관 서류면 "이 정책의 필수 서류예요 · 본인 보관")
     */
    public record MissingDocument(Long documentId, String name, DocumentReviewResult result, String note) {
    }
}
