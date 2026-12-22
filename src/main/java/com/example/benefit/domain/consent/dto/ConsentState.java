package com.example.benefit.domain.consent.dto;

import com.example.benefit.domain.consent.entity.ConsentType;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 항목별 동의 상태. version은 동의한(또는 현재) 버전, agreedAt은 미동의면 null.
 *
 * @param title        현재 약관의 항목 이름
 * @param required     필수 항목이면 true(마이페이지에서 '철회하려면 탈퇴')
 * @param versionLabel version의 화면 표시 버전(예: "1.0"). 등록되지 않은 버전이면 null
 */
public record ConsentState(ConsentType type, String title, boolean required, boolean agreed, LocalDate version,
                           String versionLabel, OffsetDateTime agreedAt) {
}
