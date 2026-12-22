package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.collection.service.PolicyRegions.Region;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PolicyRegionsTest {

    @Test
    void 시도_시군구_이름은_시도_코드에_시군구_이름을_붙이고_옛_이름은_지금_시도로_바꾼다() {
        assertThat(PolicyRegions.ofNames("서울특별시", "강남구")).containsExactly(new Region("11", "서울특별시 강남구"));
        assertThat(PolicyRegions.ofNames("경기도", "")).containsExactly(new Region("41", "경기도"));
        assertThat(PolicyRegions.ofNames("강원도", "춘천시")).containsExactly(new Region("51", "강원특별자치도 춘천시"));
        assertThat(PolicyRegions.ofNames("전라북도", null)).containsExactly(new Region("52", "전북특별자치도"));
        assertThat(PolicyRegions.ofNames("어딘가", "강남구")).isNull();
        assertThat(PolicyRegions.ofNames(null, null)).isNull();
    }

    @Test
    void 기관명이_시도로_시작하면_그_지역이고_아니면_모른다() {
        assertThat(PolicyRegions.ofOrganization("서울특별시 마포구 복지정책과")).isEqualTo(new Region("11", "서울특별시 마포구"));
        assertThat(PolicyRegions.ofOrganization("서울특별시 마포구청")).isEqualTo(new Region("11", "서울특별시 마포구"));
        assertThat(PolicyRegions.ofOrganization("서울특별시 청년정책과")).isEqualTo(new Region("11", "서울특별시"));
        assertThat(PolicyRegions.ofOrganization("서울특별시교육청")).isEqualTo(new Region("11", "서울특별시"));
        assertThat(PolicyRegions.ofOrganization("경기도 수원시")).isEqualTo(new Region("41", "경기도 수원시"));
        assertThat(PolicyRegions.ofOrganization("부산시")).isEqualTo(new Region("26", "부산광역시"));
        assertThat(PolicyRegions.ofOrganization("보건복지부")).isNull();
        assertThat(PolicyRegions.ofOrganization("서울대학교")).isNull();
        // 이름만으로는 시도를 모르는 시군구(경기도 광주시·제주특별자치도 제주시 등)는 지역으로 보지 않는다
        assertThat(PolicyRegions.ofOrganization("광주시")).isNull();
        assertThat(PolicyRegions.ofOrganization("마포구")).isNull();
        assertThat(PolicyRegions.ofOrganization(" ")).isNull();
    }

    @Test
    void 온통청년_지역_코드는_시군구_코드를_그대로_쓰고_시도_코드는_시도로_본다() {
        assertThat(PolicyRegions.ofCodes("11440, 11680")).containsExactly(
                new Region("11440", "서울특별시"), new Region("11680", "서울특별시"));
        assertThat(PolicyRegions.ofCodes("41000")).containsExactly(new Region("41", "경기도"));
        // 시도 전체가 있으면 그 시도의 시군구는 따로 두지 않는다
        assertThat(PolicyRegions.ofCodes("11000,11440,26110")).containsExactly(
                new Region("11", "서울특별시"), new Region("26110", "부산광역시"));
        // 옛 강원(42)·전북(45) 코드는 지금 시도로
        assertThat(PolicyRegions.ofCodes("42110")).containsExactly(new Region("51", "강원특별자치도"));
    }

    @Test
    void 온통청년_지역_코드가_시도_15곳_이상이면_전국이고_아는_코드가_없으면_모른다() {
        String fifteen = Stream.of("11", "26", "27", "28", "29", "30", "31", "36", "41", "43", "44", "46", "47", "48", "50")
                .map(sido -> sido + "110")
                .collect(Collectors.joining(","));
        assertThat(PolicyRegions.ofCodes(fifteen)).isEqualTo(PolicyRegions.NATIONWIDE);
        assertThat(PolicyRegions.ofCodes(fifteen.substring(6))).hasSize(14);
        assertThat(PolicyRegions.ofCodes("99999,abc")).isNull();
        assertThat(PolicyRegions.ofCodes("")).isNull();
    }

    @Test
    void 지역_범위는_모르면_null_빈_목록이면_전국_아니면_지역() {
        assertThat(PolicyRegions.scope(null)).isNull();
        assertThat(PolicyRegions.scope(PolicyRegions.NATIONWIDE)).isEqualTo("NATIONWIDE");
        assertThat(PolicyRegions.scope(List.of(new Region("11", "서울특별시")))).isEqualTo("LOCAL");
    }
}
