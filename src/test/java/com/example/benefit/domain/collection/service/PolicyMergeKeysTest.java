package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PolicyMergeKeysTest {

    @Test
    void 띄어쓰기_기호_호환_문자만_다른_정책명은_같은_키다() {
        String key = PolicyMergeKeys.of("국민취업지원제도(Ⅰ유형)", "고용노동부");

        assertThat(key).isEqualTo("국민취업지원제도i유형|고용노동부");
        assertThat(PolicyMergeKeys.of("국민 취업지원 제도 (I 유형)", "고용노동부")).isEqualTo(key);
        assertThat(PolicyMergeKeys.of("국민취업지원제도·Ⅰ유형", "고용노동부")).isEqualTo(key);
    }

    @Test
    void 연도나_유형이_다르면_다른_키다() {
        assertThat(PolicyMergeKeys.of("2026년 청년 월세 지원", "국토교통부"))
                .isNotEqualTo(PolicyMergeKeys.of("2027년 청년 월세 지원", "국토교통부"));
        assertThat(PolicyMergeKeys.of("국민취업지원제도(Ⅰ유형)", "고용노동부"))
                .isNotEqualTo(PolicyMergeKeys.of("국민취업지원제도(Ⅱ유형)", "고용노동부"));
    }

    @Test
    void 기관은_부처_이름만_보고_뒤에_붙은_부서는_보지_않는다() {
        assertThat(PolicyMergeKeys.of("청년 월세 지원", "국토교통부 주거복지정책과"))
                .isEqualTo(PolicyMergeKeys.of("청년 월세 지원", "국토교통부"));
        assertThat(PolicyMergeKeys.of("청년 월세 지원", "국토교통부"))
                .isNotEqualTo(PolicyMergeKeys.of("청년 월세 지원", "보건복지부"));
        assertThat(PolicyMergeKeys.organizationKey("국세청")).isEqualTo("국세청");
    }

    @Test
    void 지자체는_시도와_시군구까지_보고_지역이_다르면_다른_키다() {
        assertThat(PolicyMergeKeys.organizationKey("서울특별시 마포구 복지정책과")).isEqualTo("서울특별시마포구");
        assertThat(PolicyMergeKeys.organizationKey("서울특별시 마포구청")).isEqualTo("서울특별시마포구");
        assertThat(PolicyMergeKeys.organizationKey("서울특별시 청년정책과")).isEqualTo("서울특별시");
        assertThat(PolicyMergeKeys.organizationKey("경기도청")).isEqualTo("경기도");
        assertThat(PolicyMergeKeys.organizationKey("강원특별자치도 춘천시")).isEqualTo("강원특별자치도춘천시");
        assertThat(PolicyMergeKeys.of("청년 월세 지원", "서울특별시 마포구"))
                .isNotEqualTo(PolicyMergeKeys.of("청년 월세 지원", "서울특별시 강남구"));
        assertThat(PolicyMergeKeys.of("청년 월세 지원", "부산광역시 중구"))
                .isNotEqualTo(PolicyMergeKeys.of("청년 월세 지원", "대구광역시 중구"));
    }

    @Test
    void 정책명이나_기관이_없으면_키가_없다() {
        assertThat(PolicyMergeKeys.of(null, "고용노동부")).isNull();
        assertThat(PolicyMergeKeys.of("국민취업지원제도", null)).isNull();
        assertThat(PolicyMergeKeys.of("국민취업지원제도", " - ")).isNull();
        assertThat(PolicyMergeKeys.of("···", "고용노동부")).isNull();
    }

    @Test
    void 긴_정책명은_열_길이에_맞춰_자른다() {
        assertThat(PolicyMergeKeys.of("가".repeat(300), "고용노동부")).hasSize(PolicyMergeKeys.MAX_LENGTH);
    }
}
