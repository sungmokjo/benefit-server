package com.example.benefit.domain.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** API-006. email은 소셜이 이메일을 주지 않은 경우에만 쓰는 알림 수신용(선택). */
public record SocialSignupRequest(
        @NotBlank String signupToken,
        @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "YYYY-MM 형식으로 입력해 주세요") String birthYearMonth,
        @Email @Size(max = 320) String email
) {
}
