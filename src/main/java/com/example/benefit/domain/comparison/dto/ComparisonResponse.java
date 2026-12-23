package com.example.benefit.domain.comparison.dto;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import java.util.List;
import java.util.Map;

/**
 * API-057 정책 비교표. 행마다 정책별 값을 같은 순서(policies 순서)로 준다.
 *
 * @param factSentences 원문 값만으로 만든 사실 문장(추천·판정 문장은 만들지 않는다)
 * @param notices       비교할 때 주의할 점(유형·주기 차이, '최대' 금액)
 */
public record ComparisonResponse(List<PolicyRef> policies, List<Row> rows, List<String> factSentences, List<String> notices) {

    /**
     * 비교표 열 머리.
     *
     * @param status      지금 프로필로 다시 판정한 상태. 검수된 조건이 없어 판정하지 않으면 NOT_JUDGED(화면의 '판정 정보 없음')
     * @param statusLabel 상태 문구
     */
    public record PolicyRef(Long policyId, String name, String organization, MatchStatus status, String statusLabel) {
    }

    /**
     * 비교표의 행. 명세(API-057)의 항목 순서대로 준다.
     *
     * @param item AMOUNT(지원 금액), SUPPORT_PERIOD(지원 기간), ELIGIBILITY(지원 자격), INCOME_CONDITION(소득 기준),
     *             APPLY_PERIOD(신청 기간), DOCUMENTS(필요 서류), DUPLICATE(중복 수혜), APPLY_METHOD(신청 방법)
     */
    public record Row(String item, String label, List<Value> values) {
    }

    /**
     * @param structured 기계가 읽는 값(없으면 null)
     * @param highlight  같은 기준으로 비교할 수 있을 때 눈에 띄게 보일 칸
     * @param result     내 상황 기준 결과(소득 기준·중복 수혜 칸). PASS 충족(✓), UNKNOWN 확인 필요(?), FAIL 미충족.
     *                   판단하지 않는 칸이면 null
     */
    public record Value(Long policyId, String text, Map<String, Object> structured, boolean highlight, RuleResult result) {
    }
}
