package com.example.benefit.followup;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.AnswerType;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.FollowUpQuestion;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse.Option;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.ShowIf;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 보완 입력 프로필 필드 → 보완 질문 생성 (ONB-04).
 *
 * <p>판정이 실제로 읽는 구조화 필드만 정의한 <b>닫힌</b> 카탈로그다. 여기 없는 필드는 질문을 만들지 않는다
 * — 카탈로그에 없는 필드를 선택지 없는 자유 입력으로 물으면, 코드값({@code EMPLOYED} 등)과 비교하는
 * {@code ConditionEvaluator}가 사용자가 적은 문자열("재직")을 FAIL로 처리해 사실대로 답해도 "대상 아님"이
 * 되기 때문이다. 코드값 필드에는 선택지(options)를 둔다.
 *
 * <p>각 필드는 원래 입력 단계({@link OnboardingStep})와 저장 키도 함께 안다. 보완 답변을 그 단계·키에
 * 저장해야 나중에 내 정보에서 고친 값이 보완 답변을 덮어쓸 수 있다(저장 단계가 어긋나면 옛 답변이 계속 이긴다).
 *
 * <p>상황 입력(API-015) 질문도 BASIC 외 단계는 이 카탈로그에서 만든다({@link #onboardingFields}) — 키·선택지 값을
 * 한 곳에서만 정해 상황 입력·보완 질문·판정이 어긋나지 않게 한다. 필드는 여기 적은 순서대로 묻는다.
 */
@Component
public class FollowUpQuestionCatalog {

    private static final String ID_PREFIX = "flup_";

    /**
     * @param step      이 필드를 원래 받는 상황 입력 단계(저장 위치)
     * @param storageKey 프로필 저장 키. 거주 지역은 질문 키가 regionCode·sigunguCode 둘이어도 regionCode 하나로 모은다.
     * @param sensitive 민감정보(민감정보 처리 동의가 있어야 묻고 저장할 수 있음)
     */
    private record Entry(OnboardingStep step, String storageKey, String conditionName, AnswerType answerType,
                         List<Option> options, String question, boolean sensitive) {
    }

    private static final List<Option> YES_NO = List.of(new Option("true", "예"), new Option("false", "아니요"));

    private static Entry structured(OnboardingStep step, String conditionName, AnswerType answerType, String question) {
        return new Entry(step, null, conditionName, answerType, null, question, false);
    }

    private static Entry select(OnboardingStep step, String conditionName, List<Option> options, String question) {
        return new Entry(step, null, conditionName, AnswerType.SINGLE_SELECT, options, question, false);
    }

    private static Entry sensitiveYesNo(String conditionName, String question) {
        return new Entry(OnboardingStep.OTHER, null, conditionName, AnswerType.SINGLE_SELECT, YES_NO, question, true);
    }

    /** 상황 입력에서 다른 질문의 답에 따라 보여 줄 필드. 여기 없는 필드는 항상 보여 준다. */
    private static final Map<String, ShowIf> SHOW_IF = Map.of(
            // 판정(ConditionEvaluator)이 학교 유형은 졸업까지, 학년은 아직 다니는 중일 때만 쓴다
            "schoolType", new ShowIf("enrollmentStatus", List.of("ENROLLED", "ON_LEAVE", "GRADUATING", "GRADUATED")),
            "grade", new ShowIf("enrollmentStatus", List.of("ENROLLED", "ON_LEAVE", "GRADUATING")),
            "employmentStartYearMonth", new ShowIf("employmentStatus", List.of("EMPLOYED")),
            "monthlyRentRange", new ShowIf("housingType", List.of("MONTHLY_RENT")));

    /**
     * 상황 입력 질문으로 보여 줄 필드. sensitive면 민감정보 처리 동의가 있어야 답할 수 있다.
     * showIf는 이 필드를 보여 줄 조건이고, 항상 보여 주면 null이다.
     */
    public record OnboardingField(String key, String label, AnswerType answerType, List<Option> options,
                                  boolean sensitive, ShowIf showIf) {
    }

    /** 적은 순서를 지키는 읽기 전용 맵(상황 입력 질문 순서). */
    @SafeVarargs
    private static Map<String, Entry> ordered(Map.Entry<String, Entry>... entries) {
        Map<String, Entry> map = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> entry : entries) {
            map.put(entry.getKey(), entry.getValue());
        }
        return Collections.unmodifiableMap(map);
    }

    private static final Map<String, Entry> ENTRIES = ordered(
            Map.entry("birthYearMonth", structured(OnboardingStep.BASIC, "태어난 연월", AnswerType.YEAR_MONTH,
                    "태어난 연월을 알려주시면 나이 조건을 다시 확인해 드려요.")),
            // 상황 입력에서 건너뛸 수 있어, 성별 조건이 있는 정책에서 다시 묻는다
            Map.entry("gender", select(OnboardingStep.BASIC, "성별",
                    List.of(new Option("MALE", "남성"), new Option("FEMALE", "여성")),
                    "성별을 선택하면 성별 조건을 다시 확인해 드려요.")),
            // 거주 지역: 질문 키가 regionCode든 sigunguCode든 프로필에는 regionCode 하나로 저장한다.
            Map.entry("regionCode", new Entry(OnboardingStep.BASIC, "regionCode", "거주 지역", AnswerType.SINGLE_SELECT,
                    null, "거주 지역을 선택하면 지역 조건을 다시 확인해 드려요.", false)),
            Map.entry("sigunguCode", new Entry(OnboardingStep.BASIC, "regionCode", "거주 지역", AnswerType.SINGLE_SELECT,
                    null, "거주 지역을 선택하면 지역 조건을 다시 확인해 드려요.", false)),
            Map.entry("householdSize", structured(OnboardingStep.HOUSEHOLD, "가구원 수", AnswerType.NUMBER,
                    "가구원 수를 입력하면 소득 기준을 다시 확인해 드려요.")),
            Map.entry("householdType", select(OnboardingStep.HOUSEHOLD, "가구 형태",
                    List.of(new Option("ONE_PERSON", "1인 가구"), new Option("SINGLE_PARENT", "한부모 가구"),
                            new Option("MULTI_CHILD", "다자녀 가구"), new Option("GRANDPARENT", "조손 가구"),
                            new Option("GENERAL", "일반 가구")),
                    "가구 형태를 선택하면 가구 조건을 다시 확인해 드려요.")),
            Map.entry("separateHousehold", select(OnboardingStep.HOUSEHOLD, "세대 분리 여부", YES_NO,
                    "부모님과 세대가 분리되어 있는지 알려주시면 다시 확인해 드려요.")),
            Map.entry("householdMonthlyIncome", structured(OnboardingStep.ECONOMY, "가구 월소득", AnswerType.AMOUNT,
                    "가구 월소득을 입력하면 소득 조건을 다시 확인해 드려요.")),
            // 소득인정액은 대부분 모르지만 수급 여부는 안다. 이 답으로 풀리면 소득인정액을 묻지 않게 먼저 둔다
            Map.entry("welfareStatus", select(OnboardingStep.ECONOMY, "기초생활수급·차상위 여부",
                    List.of(new Option("LIVELIHOOD_OR_MEDICAL", "생계·의료급여 수급자"),
                            new Option("HOUSING_OR_EDUCATION", "주거·교육급여 수급자"),
                            new Option("NEAR_POOR", "차상위계층"), new Option("NONE", "해당 없음")),
                    "기초생활수급자나 차상위계층인지 알려주시면 다시 확인해 드려요.")),
            Map.entry("recognizedIncome", structured(OnboardingStep.ECONOMY, "소득인정액", AnswerType.AMOUNT,
                    "소득인정액을 입력하면 소득 조건을 다시 확인해 드려요.")),
            Map.entry("assetRange", select(OnboardingStep.ECONOMY, "재산 범위",
                    List.of(new Option("UNDER_50M", "5천만 원 미만"), new Option("FROM_50M_TO_100M", "5천만~1억 원"),
                            new Option("FROM_100M_TO_200M", "1억~2억 원"), new Option("FROM_200M_TO_300M", "2억~3억 원"),
                            new Option("OVER_300M", "3억 원 이상")),
                    "가구 재산 범위를 선택하면 재산 조건을 다시 확인해 드려요.")),
            Map.entry("kosafBracket", select(OnboardingStep.ECONOMY, "학자금 지원구간",
                    List.of(new Option("GA", "가구간"), new Option("NA", "나구간"), new Option("DA", "다구간"),
                            new Option("RA", "라구간"), new Option("MA", "마구간")),
                    "학자금 지원구간을 알려주시면 다시 확인해 드려요.")),
            Map.entry("educationLevel", select(OnboardingStep.EDUCATION, "최종 학력",
                    List.of(new Option("MIDDLE_SCHOOL_OR_BELOW", "중학교 졸업 이하"), new Option("HIGH_SCHOOL", "고등학교 졸업"),
                            new Option("JUNIOR_COLLEGE", "전문대학 졸업"), new Option("UNIVERSITY", "4년제 대학 졸업"),
                            new Option("GRADUATE_SCHOOL", "대학원 졸업")),
                    "최종 학력을 선택하면 학력 조건을 다시 확인해 드려요.")),
            Map.entry("enrollmentStatus", select(OnboardingStep.EDUCATION, "재학 상태",
                    List.of(new Option("ENROLLED", "재학"), new Option("ON_LEAVE", "휴학"),
                            new Option("GRADUATING", "졸업 예정"), new Option("GRADUATED", "졸업"),
                            new Option("NOT_ENROLLED", "재학 안 함")),
                    "재학 상태를 선택하면 재학 조건을 다시 확인해 드려요.")),
            // 언제 묻는지는 SHOW_IF에 있다(ConditionEvaluator, SegmentClassifier가 읽는다)
            Map.entry("schoolType", select(OnboardingStep.EDUCATION, "학교 유형",
                    List.of(new Option("HIGH_SCHOOL", "고등학교"), new Option("JUNIOR_COLLEGE", "전문대학"),
                            new Option("UNIVERSITY", "4년제 대학"), new Option("GRADUATE_SCHOOL", "대학원"),
                            new Option("CYBER_UNIVERSITY", "사이버·방송통신대"), new Option("OTHER", "기타")),
                    "다니는 학교 유형을 선택하면 학교 조건을 다시 확인해 드려요.")),
            Map.entry("grade", structured(OnboardingStep.EDUCATION, "학년", AnswerType.NUMBER,
                    "학년을 입력하면 학년 조건을 다시 확인해 드려요.")),
            Map.entry("employmentStatus", select(OnboardingStep.EMPLOYMENT, "취업 상태",
                    List.of(new Option("EMPLOYED", "재직"), new Option("SEEKING", "구직 중"),
                            new Option("NOT_SEEKING", "구직 안 함"), new Option("SELF_EMPLOYED", "자영업")),
                    "취업 상태를 선택하면 취업 조건을 다시 확인해 드려요.")),
            // 재직일 때만 의미가 있다(사회초년생 분류에 쓴다)
            Map.entry("employmentStartYearMonth", structured(OnboardingStep.EMPLOYMENT, "취업 시작 연월",
                    AnswerType.YEAR_MONTH, "지금 직장에서 일하기 시작한 연월을 알려주시면 다시 확인해 드려요.")),
            // 농어업인·창업자·예술인만 받는 정책이 많아 하나로 묶어 묻는다. 여러 개면 하나만 골라도 나머지를 '아니요'로 보지 않는다
            Map.entry("workField", select(OnboardingStep.EMPLOYMENT, "하는 일이나 준비하는 일",
                    List.of(new Option("FARMING", "농업·어업·임업 (준비 중 포함)"), new Option("BUSINESS", "사업·창업 (준비 중 포함)"),
                            new Option("ART", "예술 활동"), new Option("NONE", "해당 없음")),
                    "농어업, 창업, 예술 활동을 하거나 준비하고 있는지 알려주시면 다시 확인해 드려요.")),
            Map.entry("maritalStatus", select(OnboardingStep.OTHER, "혼인 상태",
                    List.of(new Option("SINGLE", "미혼"), new Option("MARRIED", "기혼")),
                    "혼인 상태를 선택하면 혼인 조건을 다시 확인해 드려요.")),
            Map.entry("childCount", structured(OnboardingStep.OTHER, "자녀 수", AnswerType.NUMBER,
                    "자녀 수를 입력하면 자녀 조건을 다시 확인해 드려요.")),
            // 상황 입력은 이름만 보여 준다. 조손가구가 다 큰 자녀로 답하면 손주에게 맞는 정책을 찾지 못해 이름에 적는다
            Map.entry("youngestChildBirthYearMonth", structured(OnboardingStep.OTHER,
                    "막내 자녀가 태어난 연월 (손주를 키우면 막내 손주)", AnswerType.YEAR_MONTH,
                    "막내 자녀가 태어난 연월을 알려주시면 자녀 나이 조건을 다시 확인해 드려요. 손주를 키우고 있으면 막내 손주로 답해 주세요.")),
            Map.entry("housingType", select(OnboardingStep.HOUSING, "주거 형태",
                    List.of(new Option("MONTHLY_RENT", "월세"), new Option("JEONSE", "전세"),
                            new Option("OWNED", "자가"), new Option("WITH_PARENTS", "부모님과 함께 거주")),
                    "주거 형태를 선택하면 주거 조건을 다시 확인해 드려요.")),
            Map.entry("homeless", select(OnboardingStep.HOUSING, "무주택 여부", YES_NO,
                    "무주택 여부를 선택하면 무주택 조건을 다시 확인해 드려요.")),
            // 월세일 때만 의미가 있다
            Map.entry("monthlyRentRange", select(OnboardingStep.HOUSING, "월세 범위",
                    List.of(new Option("UNDER_300K", "30만 원 미만"), new Option("FROM_300K_TO_500K", "30만~50만 원"),
                            new Option("FROM_500K_TO_700K", "50만~70만 원"), new Option("OVER_700K", "70만 원 이상")),
                    "월세 범위를 선택하면 주거 조건을 다시 확인해 드려요.")),
            Map.entry("disability", sensitiveYesNo("장애 여부",
                    "장애 여부를 선택하면 관련 조건을 다시 확인해 드려요.")),
            Map.entry("veteran", sensitiveYesNo("국가보훈 대상 여부",
                    "국가보훈 대상 여부를 선택하면 관련 조건을 다시 확인해 드려요.")),
            Map.entry("multicultural", sensitiveYesNo("다문화가정 여부",
                    "다문화가정 여부를 선택하면 관련 조건을 다시 확인해 드려요.")),
            Map.entry("northKoreanDefector", sensitiveYesNo("북한이탈주민 여부",
                    "북한이탈주민 여부를 선택하면 관련 조건을 다시 확인해 드려요.")),
            // 건강 정보다. 산모·신생아 돌봄이나 난임 시술처럼 부부가 함께 받는 정책이 많아 배우자까지 묻는다
            Map.entry("pregnancyStatus", new Entry(OnboardingStep.OTHER, null, "임신·출산 여부 (배우자 포함)",
                    AnswerType.SINGLE_SELECT,
                    List.of(new Option("PREGNANT", "임신 중"), new Option("AFTER_BIRTH", "출산한 지 1년 이내"),
                            new Option("AFTER_LOSS", "유산·사산한 지 1년 이내"),
                            new Option("PREPARING", "임신 준비 중 (난임 치료 포함)"), new Option("NONE", "해당 없음")),
                    "본인이나 배우자가 임신 중이거나 최근에 출산했는지 알려주시면 관련 조건을 다시 확인해 드려요.", true)));

    /**
     * 상황 입력 단계의 질문 필드(BASIC 제외 — BASIC은 상황 입력이 따로 정한다).
     * 다른 키로 저장되는 별칭(sigunguCode 등)은 빼고, 저장 키 그대로인 필드만 준다.
     */
    public List<OnboardingField> onboardingFields(OnboardingStep step) {
        if (step == OnboardingStep.BASIC) {
            return List.of();
        }
        return ENTRIES.entrySet().stream()
                .filter(e -> e.getValue().step() == step)
                .filter(e -> e.getValue().storageKey() == null || e.getValue().storageKey().equals(e.getKey()))
                .map(e -> new OnboardingField(e.getKey(), e.getValue().conditionName(), e.getValue().answerType(),
                        e.getValue().options(), e.getValue().sensitive(), SHOW_IF.get(e.getKey())))
                .toList();
    }

    /** 보완 질문을 만들 수 있는(카탈로그에 정의된) 모든 필드. */
    public Set<String> fields() {
        return ENTRIES.keySet();
    }

    /** 보완 질문을 만들 수 있는(카탈로그에 정의된) 필드인지. */
    public boolean has(String field) {
        return ENTRIES.containsKey(field);
    }

    /** 민감정보 처리 동의가 있어야 묻고 저장할 수 있는 필드인지. */
    public boolean isSensitive(String field) {
        Entry entry = ENTRIES.get(field);
        return entry != null && entry.sensitive();
    }

    /** 이 필드를 저장할 상황 입력 단계. */
    public OnboardingStep stepOf(String field) {
        Entry entry = ENTRIES.get(field);
        return entry != null && entry.step() != null ? entry.step() : OnboardingStep.OTHER;
    }

    /** 이 필드를 저장할 프로필 키(거주 지역은 regionCode로 모은다). */
    public String storageKeyOf(String field) {
        Entry entry = ENTRIES.get(field);
        return entry != null && entry.storageKey() != null ? entry.storageKey() : field;
    }

    /**
     * 필드 하나에 대한 보완 질문. 카탈로그에 없는 필드면 null(질문을 만들지 않는다).
     *
     * @param needsSensitiveConsent 민감정보 질문이고 아직 동의가 없으면 true로 넘긴다
     */
    public FollowUpQuestion question(String field, Long policyId, OffsetDateTime askedAt, boolean needsSensitiveConsent) {
        Entry entry = ENTRIES.get(field);
        if (entry == null) {
            return null;
        }
        Boolean requiresConsent = entry.sensitive() && needsSensitiveConsent ? Boolean.TRUE : null;
        return new FollowUpQuestion(questionId(field), policyId, entry.conditionName(),
                UnknownReason.U1_NO_USER_VALUE, entry.question(), entry.answerType(), entry.options(), askedAt,
                requiresConsent);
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
