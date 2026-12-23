package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PolicyRegionsTest {

    @Test
    void 시도_이름은_시도_코드이고_옛_이름은_지금_코드로_바꾼다() {
        assertThat(PolicyRegions.ofSido("서울특별시")).isEqualTo("11");
        assertThat(PolicyRegions.ofSido(" 경기도 ")).isEqualTo("41");
        assertThat(PolicyRegions.ofSido("강원도")).isEqualTo("51");
        assertThat(PolicyRegions.ofSido("전라북도")).isEqualTo("52");
        // 2026-07-01 광주·전남 통합: 옛 이름도 전남광주통합특별시(12)
        assertThat(PolicyRegions.ofSido("전남광주통합특별시")).isEqualTo("12");
        assertThat(PolicyRegions.ofSido("광주광역시")).isEqualTo("12");
        assertThat(PolicyRegions.ofSido("전라남도")).isEqualTo("12");
        assertThat(PolicyRegions.ofSido("어딘가")).isNull();
        assertThat(PolicyRegions.ofSido(null)).isNull();
    }

    @Test
    void 기관명이_시도로_시작하면_그_시도이고_아니면_모른다() {
        assertThat(PolicyRegions.ofOrganization("서울특별시 마포구 복지정책과")).isEqualTo("11");
        assertThat(PolicyRegions.ofOrganization("서울특별시교육청")).isEqualTo("11");
        assertThat(PolicyRegions.ofOrganization("경기도 수원시")).isEqualTo("41");
        assertThat(PolicyRegions.ofOrganization("부산시")).isEqualTo("26");
        assertThat(PolicyRegions.ofOrganization("보건복지부")).isNull();
        assertThat(PolicyRegions.ofOrganization("서울대학교")).isNull();
        // 이름만으로는 시도를 모르는 시군구(경기도 광주시·제주특별자치도 제주시 등)는 지역으로 보지 않는다
        assertThat(PolicyRegions.ofOrganization("광주시")).isNull();
        assertThat(PolicyRegions.ofOrganization("마포구")).isNull();
        assertThat(PolicyRegions.ofOrganization(" ")).isNull();
    }

    @Test
    void 온통청년_지역_코드는_시군구_하나면_그_코드이고_한_시도_안이면_시도_코드다() {
        assertThat(PolicyRegions.ofCodes("11440", null)).isEqualTo("11440");
        assertThat(PolicyRegions.ofCodes("11440, 11680", null)).isEqualTo("11");
        assertThat(PolicyRegions.ofCodes("41000", null)).isEqualTo("41");
        assertThat(PolicyRegions.ofCodes("11000,11440", null)).isEqualTo("11");
        // 옛 강원(42)·전북(45) 코드는 지금 시도 전역으로
        assertThat(PolicyRegions.ofCodes("42110", null)).isEqualTo("51");
        // 옛 광주(29)·전남(46) 코드는 전남광주통합특별시 전역으로, 새 코드(12xxx)는 그대로
        assertThat(PolicyRegions.ofCodes("29110", null)).isEqualTo("12");
        assertThat(PolicyRegions.ofCodes("46150", null)).isEqualTo("12");
        assertThat(PolicyRegions.ofCodes("12150", null)).isEqualTo("12150");
    }

    @Test
    void 온통청년_지역_코드가_여러_시도에_걸치면_전국이고_아는_코드가_없으면_다른_정보로_정한다() {
        assertThat(PolicyRegions.ofCodes("11440,26110", "11")).isNull();
        assertThat(PolicyRegions.ofCodes("99999,abc", "11")).isEqualTo("11");
        assertThat(PolicyRegions.ofCodes("", "11")).isEqualTo("11");
        assertThat(PolicyRegions.ofCodes(null, null)).isNull();
    }

    @Test
    void 비교용_코드는_시도_전역과_옛_강원_전북_코드와_세종시를_시도_코드로_줄인다() {
        assertThat(PolicyRegions.normalize(" 11440 ")).isEqualTo("11440");
        assertThat(PolicyRegions.normalize("11000")).isEqualTo("11");
        assertThat(PolicyRegions.normalize("42")).isEqualTo("51");
        assertThat(PolicyRegions.normalize("45130")).isEqualTo("52");
        assertThat(PolicyRegions.normalize("36110")).isEqualTo("36");
        assertThat(PolicyRegions.normalize("99")).isNull();
        assertThat(PolicyRegions.normalize("1144000000")).isNull();
        assertThat(PolicyRegions.normalize(null)).isNull();
        assertThat(PolicyRegions.sidoName("11440")).isEqualTo("서울특별시");
        assertThat(PolicyRegions.sidoName("45")).isEqualTo("전북특별자치도");
        assertThat(PolicyRegions.sidoName("abc")).isNull();
    }
}
