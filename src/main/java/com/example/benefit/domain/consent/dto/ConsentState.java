package com.example.benefit.domain.consent.dto;

import com.example.benefit.domain.consent.entity.ConsentType;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** 항목별 동의 상태. version은 동의한(또는 현재) 버전, agreedAt은 미동의면 null. */
public record ConsentState(ConsentType type, boolean agreed, LocalDate version, OffsetDateTime agreedAt) {
}
