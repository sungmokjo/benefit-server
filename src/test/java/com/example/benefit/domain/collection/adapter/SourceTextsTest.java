package com.example.benefit.domain.collection.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.adapter.SourceTexts.ApplyPeriod;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class SourceTextsTest {

    @Test
    void 글은_줄바꿈과_공백을_정리하고_내용이_없으면_null이다() {
        assertThat(SourceTexts.text(" 가\r\n나  \r\n\r\n\r\n\r\n다 ")).isEqualTo("가\n나\n\n다");
        assertThat(SourceTexts.text("  ")).isNull();
        assertThat(SourceTexts.text("-")).isNull();
        assertThat(SourceTexts.text("null")).isNull();
    }

    @Test
    void 글과_링크에_섞인_HTML_표기를_푼다() {
        assertThat(SourceTexts.text("시&middot;군&middot;구에 문의")).isEqualTo("시·군·구에 문의");
        assertThat(SourceTexts.url("https://www.gjtp.or.kr/home/business.cs?act=view&amp;bsnssId=2258"))
                .isEqualTo("https://www.gjtp.or.kr/home/business.cs?act=view&bsnssId=2258");
    }

    @Test
    void 날짜_두_개가_기간으로_이어지면_시작과_마감이고_원문은_남기지_않는다() {
        ApplyPeriod period = SourceTexts.applyPeriod("2026.03.02 ~ 2026.03.31");

        assertThat(period.start()).isEqualTo(LocalDateTime.of(2026, 3, 2, 0, 0));
        assertThat(period.end()).isEqualTo(LocalDateTime.of(2026, 3, 31, 23, 59, 59));
        assertThat(period.alwaysOpen()).isFalse();
        assertThat(period.text()).isNull();
        assertThat(SourceTexts.applyPeriod("20260302-20260331").end()).isEqualTo(LocalDateTime.of(2026, 3, 31, 23, 59, 59));
        assertThat(SourceTexts.applyPeriod("2026년 3월 2일(월)부터 2026년 3월 31일(화)까지").start())
                .isEqualTo(LocalDateTime.of(2026, 3, 2, 0, 0));
    }

    @Test
    void 날짜_말고_다른_말이_있으면_날짜와_함께_원문을_남긴다() {
        ApplyPeriod period = SourceTexts.applyPeriod("2026.03.02 ~ 2026.03.31 (예산 소진 시 조기 마감)");

        assertThat(period.end()).isEqualTo(LocalDateTime.of(2026, 3, 31, 23, 59, 59));
        assertThat(period.text()).isEqualTo("2026.03.02 ~ 2026.03.31 (예산 소진 시 조기 마감)");
    }

    @Test
    void 날짜가_하나면_까지는_마감_부터는_시작이다() {
        assertThat(SourceTexts.applyPeriod("2026.12.31까지").end()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        assertThat(SourceTexts.applyPeriod("~ 2026.12.31").end()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        assertThat(SourceTexts.applyPeriod("2026.03.01부터 예산 소진 시까지").start()).isEqualTo(LocalDateTime.of(2026, 3, 1, 0, 0));
    }

    @Test
    void 상시는_상시_신청이고_덧붙인_말이_있으면_원문을_남긴다() {
        assertThat(SourceTexts.applyPeriod("상시신청")).isEqualTo(ApplyPeriod.ALWAYS);
        ApplyPeriod withNote = SourceTexts.applyPeriod("상시 (예산 소진 시 마감)");
        assertThat(withNote.alwaysOpen()).isTrue();
        assertThat(withNote.text()).isEqualTo("상시 (예산 소진 시 마감)");
    }

    @Test
    void 날짜로_옮길_수_없는_기간은_원문만_남긴다() {
        assertThat(SourceTexts.applyPeriod("매년 1월 ~ 2월")).isEqualTo(ApplyPeriod.textOnly("매년 1월 ~ 2월"));
        assertThat(SourceTexts.applyPeriod("2026.03.31 ~ 2026.03.01")).isEqualTo(ApplyPeriod.textOnly("2026.03.31 ~ 2026.03.01"));
        assertThat(SourceTexts.applyPeriod(null)).isEqualTo(ApplyPeriod.NONE);
    }

    @Test
    void 마감이_9999년이면_끝이_없다() {
        assertThat(SourceTexts.endOf(LocalDate.of(9999, 12, 31))).isNull();
    }

    @Test
    void 시각은_여러_형식을_읽는다() {
        assertThat(SourceTexts.dateTime("20261020153000")).isEqualTo(LocalDateTime.of(2026, 10, 20, 15, 30));
        assertThat(SourceTexts.dateTime("2026-10-20 15:30:00")).isEqualTo(LocalDateTime.of(2026, 10, 20, 15, 30));
        assertThat(SourceTexts.dateTime("2026-10-20")).isEqualTo(LocalDateTime.of(2026, 10, 20, 0, 0));
        assertThat(SourceTexts.dateTime("20260230")).isNull();
        assertThat(SourceTexts.dateTime("모름")).isNull();
    }

    @Test
    void 링크는_http만_받고_주소만_있으면_https를_붙인다() {
        assertThat(SourceTexts.url("https://www.gov.kr/a?b=1")).isEqualTo("https://www.gov.kr/a?b=1");
        assertThat(SourceTexts.url("www.kosaf.go.kr")).isEqualTo("https://www.kosaf.go.kr");
        assertThat(SourceTexts.url("https://a.go.kr https://b.go.kr")).isEqualTo("https://a.go.kr");
        assertThat(SourceTexts.url("javascript:alert(1)")).isNull();
        assertThat(SourceTexts.url("주민센터 방문")).isNull();
    }

    @Test
    void 정책_유형은_원천의_지원유형_말로_고른다() {
        assertThat(SourceTexts.policyType("현금")).isEqualTo(PolicyType.CASH);
        assertThat(SourceTexts.policyType("현금(감면)")).isEqualTo(PolicyType.REDUCTION);
        assertThat(SourceTexts.policyType("융자")).isEqualTo(PolicyType.LOAN);
        assertThat(SourceTexts.policyType("전자바우처")).isEqualTo(PolicyType.VOUCHER);
        assertThat(SourceTexts.policyType("현물지급")).isEqualTo(PolicyType.SERVICE);
        assertThat(SourceTexts.policyType("기타")).isNull();
        assertThat(SourceTexts.policyType((String) null)).isNull();
    }

    @Test
    void 인증키는_Encoding_키를_넣어도_한_번_풀고_글에서_가린다() {
        ApiKey key = ApiKey.of("abc%2Bdef%2Fghi%3D%3D");

        assertThat(key.value()).isEqualTo("abc+def/ghi==");
        assertThat(key.scrub("GET https://x?serviceKey=abc%2Bdef%2Fghi%3D%3D&a=1 abc+def/ghi=="))
                .isEqualTo("GET https://x?serviceKey=****&a=1 ****");
        assertThat(key.toString()).doesNotContain("abc");
        assertThat(ApiKey.of("  ").present()).isFalse();
    }
}
