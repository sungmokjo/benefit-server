package com.example.benefit.domain.consent.dto;

import com.example.benefit.domain.consent.entity.ConsentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** API-012 동의 변경. version은 화면에 보여준 약관 버전. 가입 화면의 '전체 동의'는 6개 항목을 모두 보낸다. */
public record ConsentUpdateRequest(@NotEmpty @Size(max = 6) List<@Valid @NotNull Item> consents) {

    public record Item(@NotNull ConsentType type, @NotNull LocalDate version, @NotNull Boolean agreed) {
    }
}
