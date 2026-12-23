package com.example.benefit.followup;

import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.AnswerType;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.FollowUpQuestion;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.Option;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 보완 입력 프로필 필드 → 보완 질문 생성 (ONB-04).
 *
 * <p>온보딩 질문 카탈로그가 BASIC 외에는 아직 미확정(placeholder)이라, 판정이 실제로 쓰는 구조화 필드
 * (생년월·지역·가구원 수·소득·학자금 구간)만 최소 문구를 둔다. 그 밖의 필드는 일반 폴백으로 만든다.
 * 풍부한 문구·선택지는 온보딩 카탈로그 확정 시 후속 작업.
 */
@Component
public class FollowUpQuestionCatalog {

    private static final String ID_PREFIX = "flup_";

    private record Entry(String conditionName, AnswerType answerType, List<Option> options, String question) {
    }

    private static final Map<String, Entry> ENTRIES = Map.of(
            "birthYearMonth", new Entry("태어난 연월", AnswerType.YEAR_MONTH, null,
                    "태어난 연월을 알려주시면 나이 조건을 다시 확인해 드려요."),
            "regionCode", new Entry("거주 지역", AnswerType.SINGLE_SELECT, null,
                    "거주 지역을 선택하면 지역 조건을 다시 확인해 드려요."),
            "sigunguCode", new Entry("거주 지역", AnswerType.SINGLE_SELECT, null,
                    "거주 지역을 선택하면 지역 조건을 다시 확인해 드려요."),
            "householdSize", new Entry("가구원 수", AnswerType.NUMBER, null,
                    "가구원 수를 입력하면 소득 기준을 다시 확인해 드려요."),
            "householdMonthlyIncome", new Entry("가구 월소득", AnswerType.AMOUNT, null,
                    "가구 월소득을 입력하면 소득 조건을 다시 확인해 드려요."),
            "recognizedIncome", new Entry("소득인정액", AnswerType.AMOUNT, null,
                    "소득인정액을 입력하면 소득 조건을 다시 확인해 드려요."),
            "kosafBracket", new Entry("학자금 지원구간", AnswerType.SINGLE_SELECT,
                    List.of(new Option("GA", "가구간"), new Option("NA", "나구간"), new Option("DA", "다구간"),
                            new Option("RA", "라구간"), new Option("MA", "마구간")),
                    "학자금 지원구간을 알려주시면 다시 확인해 드려요."));

    /** 필드 하나에 대한 보완 질문. 카탈로그에 없는 필드는 일반 폴백 문구로 만든다. */
    public FollowUpQuestion question(String field, Long policyId, OffsetDateTime askedAt) {
        Entry entry = ENTRIES.getOrDefault(field,
                new Entry(field, AnswerType.TEXT, null, "추가 정보 확인이 필요해요. 내 정보에 입력하면 다시 확인해 드려요."));
        return new FollowUpQuestion(questionId(field), policyId, entry.conditionName(),
                UnknownReason.U1_NO_USER_VALUE, entry.question(), entry.answerType(), entry.options(), askedAt);
    }

    public String questionId(String field) {
        return ID_PREFIX + field;
    }

    /** questionId에서 프로필 필드 key를 복원한다. 접두사가 없으면 그대로 돌려준다. */
    public String fieldOf(String questionId) {
        return questionId != null && questionId.startsWith(ID_PREFIX)
                ? questionId.substring(ID_PREFIX.length()) : questionId;
    }
}
