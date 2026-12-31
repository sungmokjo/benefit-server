package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ApiException.FieldError;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.FieldErrorReason;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.profile.service.ProfileAttributes;
import com.example.benefit.onboarding.dto.OnboardingQuestionsResponse.Question;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 답이 그 질문에 맞는 값인지 저장하기 전에 확인한다. 상황 입력(API-016)·내 정보 수정(API-019)·보완 질문(API-021)이 쓴다.
 * 없는 지역 코드나 없는 달처럼 판정이 읽지 못하는 값을 저장하면, 답을 했는데도 판정은 입력하지 않은 것으로 본다.
 *
 * <p>숫자의 하한과 연월 형식은 상황 입력 화면의 검사와 같다. '모름'(UNKNOWN)·'응답 안 함'(DECLINED)과 빈 값은
 * 어느 질문에서나 받는다. 오류 문구는 화면이 그대로 보여 주므로 어느 질문인지 함께 적는다.
 */
@Component
public class AnswerChecker {

    /** 사람 수·학년의 상한 */
    private static final long MAX_NUMBER = 99;
    /** 금액의 상한. 화면(자바스크립트)이 정확히 나타낼 수 있는 가장 큰 정수다. */
    private static final long MAX_AMOUNT = 9_007_199_254_740_991L;
    /** 글로 된 답의 길이. 받은 글을 그대로 저장하므로, 앞뒤 빈칸을 떼면 맞는 답이나 빈 답도 이보다 길면 받지 않는다. */
    private static final int MAX_TEXT = 100;
    /** 금액 답에 있을 수 있는 항목. 모르는 항목까지 받으면 아무 글이나 얼마든지 저장된다. */
    private static final Set<String> AMOUNT_FIELDS = Set.of("mode", "amount", "min", "max");
    /** 0이 될 수 없는 숫자 질문 */
    private static final Set<String> AT_LEAST_ONE = Set.of("householdSize", "grade");
    private static final YearMonth EARLIEST = YearMonth.of(1900, 1);
    private static final Pattern DIGITS = Pattern.compile("\\d{1,16}");
    private static final Pattern YEAR_MONTH = Pattern.compile("\\d{4}-(0[1-9]|1[0-2])");

    private final OnboardingQuestions questions;
    private final Clock clock;

    public AnswerChecker(OnboardingQuestions questions, Clock clock) {
        this.questions = questions;
        this.clock = clock;
    }

    /** 한 단계의 답을 모두 확인한다. 맞지 않는 답이 있으면 어느 것인지 모두 담아 400 INVALID_INPUT. */
    public void checkStep(OnboardingStep step, Map<String, Object> answers) {
        if (answers == null) {
            return;
        }
        Map<String, Question> asked = questions.of(step).stream()
                .collect(Collectors.toMap(Question::key, Function.identity()));
        List<FieldError> errors = new ArrayList<>();
        answers.forEach((key, value) -> problem(asked.get(key), value)
                .ifPresent(problem -> errors.add(new FieldError(key, problem.reason(), problem.message()))));
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_INPUT, errors);
        }
    }

    /**
     * 질문 하나의 답을 확인한다. 빈 답은 받지 않는다. 맞지 않으면 400 INVALID_INPUT.
     *
     * @param field 오류에 적을 요청 필드 이름
     */
    public void checkAnswer(String field, OnboardingStep step, String key, Object value) {
        if (value == null || (value instanceof String text && text.isBlank())) {
            throw ApiException.invalidField(field, FieldErrorReason.REQUIRED, "답을 입력해 주세요");
        }
        questions.of(step).stream().filter(question -> question.key().equals(key)).findFirst()
                .flatMap(question -> problem(question, value))
                .ifPresent(problem -> {
                    throw ApiException.invalidField(field, problem.reason(), problem.message());
                });
    }

    private record Problem(String reason, String message) {
    }

    /** @param question 이 답의 질문. 단계에 없는 질문이면 null */
    private Optional<Problem> problem(Question question, Object value) {
        if (question == null) {
            return format("이 단계에 없는 질문이에요");
        }
        String label = "'" + question.label() + "'";
        if (value instanceof String text && text.length() > MAX_TEXT) {
            return range(label + "의 답이 너무 길어요. " + MAX_TEXT + "자 안으로 입력해 주세요");
        }
        if (ProfileAttributes.isUnanswered(value)) {
            return Optional.empty();
        }
        return switch (question.inputType()) {
            case SINGLE_SELECT -> question.options() == null ? region(value) : select(question, label, value);
            case NUMBER -> number(question, label, value);
            case AMOUNT -> amount(label, value);
            case YEAR_MONTH -> yearMonth(label, value);
            case MULTI_SELECT, DATE, TEXT -> Optional.empty(); // 아직 이런 질문이 없다
        };
    }

    /** 예·아니요는 선택지 값("true")뿐 아니라 참·거짓(true)으로도 받는다. 판정도 둘을 같게 본다. */
    private static Optional<Problem> select(Question question, String label, Object value) {
        boolean offered = (value instanceof String || value instanceof Boolean)
                && question.options().stream().anyMatch(option -> option.value().equals(value.toString()));
        return offered ? Optional.empty() : format(label + "의 답을 선택지에서 다시 골라 주세요");
    }

    /** 선택지가 따로 없는 질문은 거주 지역뿐이다. 지역 코드 API(API-014)의 코드와, 지금 코드로 바꿔 읽는 옛 코드를 받는다. */
    private static Optional<Problem> region(Object value) {
        String code = value instanceof String text ? PolicyRegions.normalize(text) : null;
        boolean known = code != null && (code.length() == 2 || PolicyRegions.sigunguName(code) != null);
        return known ? Optional.empty() : format("거주 지역을 다시 골라 주세요");
    }

    private static Optional<Problem> number(Question question, String label, Object value) {
        long min = AT_LEAST_ONE.contains(question.key()) ? 1 : 0;
        return isWholeNumber(value, min, MAX_NUMBER) ? Optional.empty()
                : range(label + "에 " + min + "부터 " + MAX_NUMBER + "까지의 숫자를 소수점 없이 입력해 주세요");
    }

    /** 숫자만 보내거나 {mode, amount, min, max}(AmountAnswer) 모양으로 보낸다. */
    private static Optional<Problem> amount(String label, Object value) {
        boolean valid = value instanceof Map<?, ?> answer ? isAmountAnswer(answer)
                : value instanceof Number && isWon(value);
        return valid ? Optional.empty() : range(label + "에 0원 이상의 금액을 숫자로 입력해 주세요");
    }

    /** mode에서 쓰지 않는 항목은 비어 있어야 한다. 그 값은 아무도 읽지 않아, 받으면 무엇이든 저장된다. */
    private static boolean isAmountAnswer(Map<?, ?> answer) {
        if (!AMOUNT_FIELDS.containsAll(answer.keySet())) {
            return false;
        }
        Object amount = answer.get("amount");
        Object min = answer.get("min");
        Object max = answer.get("max");
        return switch (String.valueOf(answer.get("mode"))) {
            case "AMOUNT" -> isWon(amount) && min == null && max == null;
            case "RANGE" -> amount == null && isWon(min) && (max == null // 상한 없는 구간
                    || isWon(max) && whole(min).compareTo(whole(max)) <= 0);
            case "UNKNOWN", "DECLINED" -> amount == null && min == null && max == null;
            default -> false;
        };
    }

    private Optional<Problem> yearMonth(String label, Object value) {
        if (!(value instanceof String text) || !YEAR_MONTH.matcher(text).matches()) {
            return format(label + "에 연도와 월을 2003-05처럼 입력해 주세요");
        }
        YearMonth month = YearMonth.parse(text);
        return month.isBefore(EARLIEST) || month.isAfter(YearMonth.now(clock))
                ? range(label + "에 1900년 1월부터 이번 달 사이의 연도와 월을 입력해 주세요")
                : Optional.empty();
    }

    private static boolean isWon(Object value) {
        return isWholeNumber(value, 0, MAX_AMOUNT);
    }

    private static boolean isWholeNumber(Object value, long min, long max) {
        BigDecimal number = whole(value);
        return number != null && number.compareTo(BigDecimal.valueOf(min)) >= 0
                && number.compareTo(BigDecimal.valueOf(max)) <= 0;
    }

    /** 소수점 아래가 없는 숫자나 숫자로만 된 글자. 아니면 null */
    private static BigDecimal whole(Object value) {
        if (value instanceof String text) {
            if (text.length() > MAX_TEXT) { // 금액 답 안에 든 글은 여기서 처음 본다
                return null;
            }
            return DIGITS.matcher(text.strip()).matches() ? new BigDecimal(text.strip()) : null;
        }
        if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue())) { // 1e999는 무한대로 읽힌다
            return null;
        }
        return ProfileAttributes.toNumber(value).filter(it -> it.stripTrailingZeros().scale() <= 0).orElse(null);
    }

    private static Optional<Problem> format(String message) {
        return Optional.of(new Problem(FieldErrorReason.FORMAT, message));
    }

    private static Optional<Problem> range(String message) {
        return Optional.of(new Problem(FieldErrorReason.RANGE, message));
    }
}
