package com.example.benefit.domain.document.dto;

import com.example.benefit.domain.document.entity.ConditionOperator;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import java.util.List;

/**
 * 저장된 정책 서류(운영자). 저장(API-088)이 전체를 교체하므로, 요청과 같은 이름으로 줘서 고친 뒤 그대로 다시 보낼 수 있다.
 */
public record PolicyDocumentsResponse(Long policyId, List<Item> documents) {

    /**
     * @param name          서류 이름(보여주기용. 저장할 때는 documentId만 쓴다)
     * @param conditionRule '내게 필요' 자동 판정 규칙. 없으면 null
     */
    public record Item(
            Long documentId,
            String name,
            DocumentRequirement requirement,
            String conditionText,
            Rule conditionRule,
            boolean govCheck,
            String validityText,
            String sourceText,
            boolean needsAgencyCheck
    ) {
    }

    /**
     * @param value 저장한 값 그대로(참·거짓, 숫자, 문자열, IN/NOT_IN이면 목록)
     */
    public record Rule(String field, ConditionOperator operator, Object value) {
    }
}
