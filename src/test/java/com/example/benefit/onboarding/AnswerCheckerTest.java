package com.example.benefit.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.example.benefit.code.RegionCodeService;
import com.example.benefit.code.dto.RegionCode;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ApiException.FieldError;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Option;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Question;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** 저장하기 전에 답을 확인하는 기준 (API-016·019·021). 화면이 보내는 값은 막지 않아야 한다. */
class AnswerCheckerTest {

    private static final Clock DECEMBER_2026 = Clock.fixed(
            LocalDateTime.of(2026, 12, 17, 10, 0).atZone(KoreanTime.ZONE).toInstant(), KoreanTime.ZONE);

    private final OnboardingQuestions questions = new OnboardingQuestions(new FollowUpQuestionCatalog());
    private final AnswerChecker checker = new AnswerChecker(questions, DECEMBER_2026);

    @Test
    void 질문_목록의_선택지와_모름_응답_안_함_빈_값은_모두_받는다() {
        for (OnboardingStep step : OnboardingStep.values()) {
            for (Question question : questions.of(step)) {
                if (question.options() != null) {
                    question.options().stream().map(Option::value).forEach(value -> accepts(step, question.key(), value));
                }
                Stream.of("UNKNOWN", "DECLINED", "", null).forEach(value -> accepts(step, question.key(), value));
            }
        }
    }

    @Test
    void 지역_코드_목록의_시도와_시군구를_모두_받는다() {
        List<String> codes = new RegionCodeService().getRegions().stream()
                .flatMap(sido -> Stream.concat(Stream.of(sido), sido.children() == null ? Stream.empty() : sido.children().stream()))
                .map(RegionCode::code).toList();

        assertThat(codes).hasSizeGreaterThan(200).allSatisfy(code -> accepts(OnboardingStep.BASIC, "regionCode", code));
    }

    static Stream<Arguments> 화면이_보내는_값() {
        return Stream.of(
                arguments(OnboardingStep.BASIC, "birthYearMonth", "2003-05"),
                arguments(OnboardingStep.BASIC, "birthYearMonth", "2026-12"),
                arguments(OnboardingStep.BASIC, "regionCode", "29170"), // 지금은 없는 광주 북구의 옛 코드
                arguments(OnboardingStep.HOUSEHOLD, "householdSize", 1),
                arguments(OnboardingStep.HOUSEHOLD, "householdSize", "3"),
                arguments(OnboardingStep.HOUSEHOLD, "separateHousehold", true),
                arguments(OnboardingStep.EDUCATION, "grade", 5),
                arguments(OnboardingStep.EMPLOYMENT, "employmentStartYearMonth", "2024-03"),
                arguments(OnboardingStep.OTHER, "childCount", 0),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", 0),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", 9_007_199_254_740_991L),
                // 보완 질문에서 답한 금액은 이 모양으로 저장되고, 상황 입력 화면이 그대로 다시 보낸다
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("mode", "AMOUNT", "amount", 2_500_000)),
                arguments(OnboardingStep.ECONOMY, "recognizedIncome", Map.of("mode", "RANGE", "min", 1_000_000, "max", 2_000_000)),
                arguments(OnboardingStep.ECONOMY, "recognizedIncome", Map.of("mode", "RANGE", "min", 8_000_000)),
                arguments(OnboardingStep.ECONOMY, "recognizedIncome", Map.of("mode", "UNKNOWN")));
    }

    @ParameterizedTest
    @MethodSource("화면이_보내는_값")
    void 화면이_보내는_값을_받는다(OnboardingStep step, String key, Object value) {
        accepts(step, key, value);
    }

    /** 빈 답과 앞뒤 빈칸은 받아 주지만, 받은 글을 그대로 저장하므로 얼마든지 길어서는 안 된다. */
    @Test
    void 글로_된_답은_어느_질문이든_100자까지만_받는다() {
        for (OnboardingStep step : OnboardingStep.values()) {
            for (Question question : questions.of(step)) {
                accepts(step, question.key(), " ".repeat(100));
                assertThat(catchThrowableOfType(ApiException.class,
                        () -> checker.checkStep(step, Map.of(question.key(), " ".repeat(101)))))
                        .as(question.key()).isNotNull()
                        .satisfies(error -> assertThat(error.fieldErrors().getFirst().reason()).isEqualTo("RANGE"));
            }
        }
        accepts(OnboardingStep.BASIC, "regionCode", "11" + " ".repeat(98));
        assertThat(catchThrowableOfType(ApiException.class,
                () -> checker.checkStep(OnboardingStep.BASIC, Map.of("regionCode", "11" + " ".repeat(99))))).isNotNull();
    }

    static Stream<Arguments> 맞지_않는_값() {
        return Stream.of(
                arguments(OnboardingStep.BASIC, "regionCode", "99999", "FORMAT"),
                arguments(OnboardingStep.BASIC, "regionCode", "11999", "FORMAT"), // 시도는 있지만 시군구가 없다
                arguments(OnboardingStep.BASIC, "regionCode", "서울", "FORMAT"),
                arguments(OnboardingStep.BASIC, "regionCode", 11620, "FORMAT"), // 판정은 글자만 읽는다
                arguments(OnboardingStep.BASIC, "birthYearMonth", "9999-99", "FORMAT"),
                arguments(OnboardingStep.BASIC, "birthYearMonth", "2003-5", "FORMAT"),
                arguments(OnboardingStep.BASIC, "birthYearMonth", 200305, "FORMAT"),
                arguments(OnboardingStep.BASIC, "birthYearMonth", "2027-01", "RANGE"),
                arguments(OnboardingStep.BASIC, "birthYearMonth", "1899-12", "RANGE"),
                arguments(OnboardingStep.BASIC, "gender", "female", "FORMAT"),
                arguments(OnboardingStep.HOUSEHOLD, "householdSize", 0, "RANGE"),
                arguments(OnboardingStep.HOUSEHOLD, "householdSize", 2.5, "RANGE"),
                arguments(OnboardingStep.HOUSEHOLD, "householdSize", 4_294_967_297L, "RANGE"), // int로 읽으면 1이 된다
                arguments(OnboardingStep.HOUSEHOLD, "householdSize", Double.POSITIVE_INFINITY, "RANGE"), // JSON의 1e999
                arguments(OnboardingStep.HOUSEHOLD, "householdSize", "세 명", "RANGE"),
                arguments(OnboardingStep.HOUSEHOLD, "householdSize", List.of(3), "RANGE"),
                arguments(OnboardingStep.EDUCATION, "grade", 0, "RANGE"),
                arguments(OnboardingStep.EDUCATION, "enrollmentStatus", "재학", "FORMAT"),
                arguments(OnboardingStep.EDUCATION, "enrollmentStatus", List.of("ENROLLED"), "FORMAT"),
                arguments(OnboardingStep.HOUSING, "homeless", "yes", "FORMAT"),
                arguments(OnboardingStep.OTHER, "childCount", -1, "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", -1, "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", 1.5, "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Double.POSITIVE_INFINITY, "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", "2500000", "RANGE"), // 판정은 숫자만 읽는다
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("amount", 1), "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("mode", "AMOUNT"), "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("mode", "RANGE", "min", 2, "max", 1), "RANGE"),
                // 정해진 항목이 아닌 것까지 받으면 얼마든지 큰 값을 넣어 둘 수 있다
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("mode", "UNKNOWN", "memo", "가나다"), "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("mode", "UNKNOWN", "amount", "가나다"), "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("mode", "DECLINED", "max", List.of("가나다")), "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("mode", "AMOUNT", "amount", 1, "min", "가나다"), "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome", Map.of("mode", "RANGE", "min", 1, "amount", "가나다"), "RANGE"),
                arguments(OnboardingStep.ECONOMY, "householdMonthlyIncome",
                        Map.of("mode", "AMOUNT", "amount", "1" + " ".repeat(100)), "RANGE"),
                arguments(OnboardingStep.HOUSEHOLD, "size", 3, "FORMAT"), // 없는 질문
                arguments(OnboardingStep.OTHER, "birthYearMonth", "2003-05", "FORMAT")); // 다른 단계의 질문
    }

    @ParameterizedTest
    @MethodSource("맞지_않는_값")
    void 맞지_않는_값은_이유와_함께_거부한다(OnboardingStep step, String key, Object value, String reason) {
        ApiException error = catchThrowableOfType(ApiException.class, () -> checker.checkStep(step, Map.of(key, value)));

        assertThat(error.errorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
        assertThat(error.fieldErrors()).singleElement().satisfies(field -> {
            assertThat(field.field()).isEqualTo(key);
            assertThat(field.reason()).isEqualTo(reason);
        });
    }

    @Test
    void 틀린_답이_여럿이면_어느_질문인지_모두_알려_준다() {
        ApiException error = catchThrowableOfType(ApiException.class, () -> checker.checkStep(OnboardingStep.HOUSEHOLD,
                Map.of("householdSize", 0, "householdType", "없는 형태", "separateHousehold", "true")));

        assertThat(error.fieldErrors()).extracting(FieldError::message).containsExactlyInAnyOrder(
                "'가구원 수'에 1부터 99까지의 숫자를 소수점 없이 입력해 주세요",
                "'가구 형태'의 답을 선택지에서 다시 골라 주세요");
    }

    @Test
    void 질문_하나의_답은_비어_있으면_받지_않고_요청_필드_이름으로_알려_준다() {
        ApiException blank = catchThrowableOfType(ApiException.class,
                () -> checker.checkAnswer("value", OnboardingStep.HOUSEHOLD, "householdSize", " "));
        ApiException wrong = catchThrowableOfType(ApiException.class,
                () -> checker.checkAnswer("value", OnboardingStep.HOUSEHOLD, "householdSize", 0));

        assertThat(blank.fieldErrors()).extracting(FieldError::field, FieldError::reason)
                .containsExactly(tuple("value", "REQUIRED"));
        assertThat(wrong.fieldErrors()).extracting(FieldError::field, FieldError::reason)
                .containsExactly(tuple("value", "RANGE"));
        assertThatCode(() -> checker.checkAnswer("value", OnboardingStep.HOUSEHOLD, "householdSize", 3))
                .doesNotThrowAnyException();
    }

    private void accepts(OnboardingStep step, String key, Object value) {
        assertThatCode(() -> checker.checkStep(step, Collections.singletonMap(key, value)))
                .as("%s %s = %s", step, key, value).doesNotThrowAnyException();
    }
}
