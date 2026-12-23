package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdentifierMaskerTest {

    @Test
    void 주민등록번호는_성별_자리까지만_남긴다() {
        IdentifierMasker.Masked masked = IdentifierMasker.mask("본인 900101-1234567 / 자녀 2003033456789 / 면허 11-22-333333-44");

        assertThat(masked.text()).isEqualTo("본인 900101-1****** / 자녀 200303-3****** / 면허 11-22-******-**");
        assertThat(masked.identifierCount()).isEqualTo(2);
    }

    @Test
    void 붙임표나_전각_하이픈으로_적은_번호와_여권번호도_가린다() {
        assertThat(IdentifierMasker.mask("900101\u20131234567 / 900101\uFF0D1234567 / 900101 \u2212 1234567").text())
                .doesNotContain("1234567").contains("900101-1******");
        assertThat(IdentifierMasker.mask("11\u201322\u2013333333\u201344").text()).isEqualTo("11-22-******-**");
        assertThat(IdentifierMasker.mask("여권 M12345678, M123A4567 / 문서번호 AM12345678, M1234567").text())
                .isEqualTo("여권 M********, M******** / 문서번호 AM12345678, M1234567");
    }

    @Test
    void 사진에서_숫자_사이가_벌어지게_읽힌_번호도_가린다() {
        assertThat(IdentifierMasker.mask("본인 9 0 0101 - 1 234 567").text()).isEqualTo("본인 900101-1******");
    }

    @Test
    void 숫자_몇_개를_비슷한_영문자로_읽은_번호는_통째로_가린다() {
        IdentifierMasker.Masked masked = IdentifierMasker.mask("자녀 O4O3O3-32345G7 / 본인 90O101-l234567");

        assertThat(masked.text()).isEqualTo("자녀 ******-******* / 본인 ******-*******");
        assertThat(masked.identifierCount()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"900101 1234567", "900101  1234567", "900101\n1234567", "900101~1234567", "900101.1234567", "900101_1234567",
            "900101=1234567", "900101\u00B71234567", "900101--1234567", "90 0101 1234567", "9001011234 567"})
    void 하이픈이_사라지거나_다른_기호로_읽힌_번호도_가린다(String number) {
        IdentifierMasker.Masked masked = IdentifierMasker.mask("본인 홍길동 " + number + " 세대주");

        assertThat(masked.text()).isEqualTo("본인 홍길동 900101-1****** 세대주");
        assertThat(masked.identifierCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"900101-123456", "900101-12345678"})
    void 숫자를_하나_빠뜨리거나_더_읽은_번호도_가린다(String number) {
        assertThat(IdentifierMasker.mask("본인 " + number).text()).isEqualTo("본인 900101-1******");
    }

    @ParameterizedTest
    @ValueSource(strings = {"90O101 l234567", "90O101~l234567", "900101-l23456"})
    void 영문자로_바뀌고_하이픈도_달라진_번호는_통째로_가린다(String number) {
        assertThat(IdentifierMasker.mask("본인 " + number).text()).isEqualTo("본인 ******-*******");
    }

    @Test
    void 벌어지거나_하이픈이_사라진_면허번호와_여권번호도_가린다() {
        assertThat(IdentifierMasker.mask("면허 11 22 333333 44").text()).isEqualTo("면허 11-22-******-**");
        assertThat(IdentifierMasker.mask("면허 11-22-333 333-44").text()).isEqualTo("면허 11-22-******-**");
        assertThat(IdentifierMasker.mask("면허 11  -  22  -  333333  -  44").text()).isEqualTo("면허 11-22-******-**");
        assertThat(IdentifierMasker.mask("여권 M1234 5678").text()).isEqualTo("여권 M********");
    }

    @ParameterizedTest
    @ValueSource(strings = {"900101-1******", "900101-*******", "******-*******", "900101-1*****", "900101-********"})
    void 가려서_발급된_번호도_사람_수로_센다(String number) {
        assertThat(IdentifierMasker.mask("본인 홍길동 " + number + " 세대주").identifierCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"발급일 2026-12-17", "사업자등록번호 123-45-67890", "계좌 110-123-456789", "문서번호 ABCDEF-GHIJKLM", "전화 02-1234-5678",
            "전화 010 1234 5678", "합계 250000 3000000", "금액 900101 1,234,567", "계좌 123456-12-123456", "문서확인번호 1605-0112-3456-7890",
            "2026.12.17 1234567", "처리시각 20261217 123456",
            "문서번호 A12345 20261217", "문서번호 LH2026 1234567"})
    void 다른_번호는_그대로_둔다(String text) {
        assertThat(IdentifierMasker.mask(text)).isEqualTo(new IdentifierMasker.Masked(text, 0));
    }
}
