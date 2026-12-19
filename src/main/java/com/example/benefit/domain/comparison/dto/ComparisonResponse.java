package com.example.benefit.domain.comparison.dto;

import java.util.List;
import java.util.Map;

/**
 * API-057 정책 비교표. 행마다 정책별 값을 같은 순서(policies 순서)로 준다.
 *
 * @param factSentences 원문 값만으로 만든 사실 문장(추천·판정 문장은 만들지 않는다)
 * @param notices       비교할 때 주의할 점(유형·주기 차이, '최대' 금액)
 */
public record ComparisonResponse(List<PolicyRef> policies, List<Row> rows, List<String> factSentences, List<String> notices) {

    public record PolicyRef(Long policyId, String name) {
    }

    /** key: AMOUNT, SUPPORT_PERIOD, ELIGIBILITY, INCOME_CONDITION, APPLY_PERIOD, DOCUMENTS, DUPLICATE, APPLY_METHOD */
    public record Row(String key, String label, List<Value> values) {
    }

    /**
     * @param structured 기계가 읽는 값(없으면 null)
     * @param highlight  같은 기준으로 비교할 수 있을 때 눈에 띄게 보일 칸
     */
    public record Value(Long policyId, String text, Map<String, Object> structured, boolean highlight) {
    }
}
