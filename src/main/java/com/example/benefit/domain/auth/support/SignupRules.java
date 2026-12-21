package com.example.benefit.domain.auth.support;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/**
 * 가입 공통 규칙: 이메일 정규화, 출생연월·만 14세 확인 (API-006).
 */
public final class SignupRules {

    public static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int MIN_AGE = 14;

    private SignupRules() {
    }

    public static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public static YearMonth parseBirthYearMonth(String value) {
        try {
            YearMonth birth = YearMonth.parse(value);
            if (birth.isAfter(YearMonth.now(KST))) {
                throw invalid("birthYearMonth", "출생연월을 다시 확인해 주세요");
            }
            return birth;
        } catch (DateTimeParseException | NullPointerException e) {
            throw invalid("birthYearMonth", "YYYY-MM 형식으로 입력해 주세요");
        }
    }

    /**
     * 출생연월만 알기 때문에 생일 달에는 아직 생일이 지나지 않은 것으로 보고 센다(만 14세 미만 보호 쪽으로 판단).
     */
    public static void requireAtLeast14(YearMonth birth) {
        LocalDate today = LocalDate.now(KST);
        int age = today.getYear() - birth.getYear();
        if (today.getMonthValue() <= birth.getMonthValue()) {
            age--;
        }
        if (age < MIN_AGE) {
            throw new ApiException(ErrorCode.UNDER_AGE_14);
        }
    }

    private static ApiException invalid(String field, String message) {
        return new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                List.of(new ApiException.FieldError(field, "FORMAT", message)));
    }
}
