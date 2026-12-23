package com.example.benefit.common.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 마감 정책 카드용 재신청 안내(reapplyGuide) 생성 규칙. */
class ReapplyGuideTest {

    @Test
    void closed_with_url_keeps_url_and_uses_linked_message() {
        ReapplyGuide g = ReapplyGuide.closed("https://x.kr/a");
        assertThat(g.sourceUrl()).isEqualTo("https://x.kr/a");
        assertThat(g.message()).contains("공고처에서 확인");
    }

    @Test
    void closed_without_url_has_null_url_and_waiting_message() {
        ReapplyGuide g = ReapplyGuide.closed(null);
        assertThat(g.sourceUrl()).isNull();
        assertThat(g.message()).contains("기다려");
    }

    @Test
    void closed_with_blank_url_is_treated_as_no_url() {
        ReapplyGuide g = ReapplyGuide.closed("   ");
        assertThat(g.sourceUrl()).isNull();
        assertThat(g.message()).contains("기다려");
    }
}
