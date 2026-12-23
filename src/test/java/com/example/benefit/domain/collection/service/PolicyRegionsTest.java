package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.collection.service.PolicyRegions.Target;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PolicyRegionsTest {

    private static final Target SEOUL = new Target("11", null);

    @Test
    void 시도_이름은_시도_코드이고_옛_이름은_지금_코드로_바꾼다() {
        assertThat(PolicyRegions.ofSido("서울특별시")).isEqualTo("11");
        assertThat(PolicyRegions.ofSido(" 경기도 ")).isEqualTo("41");
        assertThat(PolicyRegions.ofSido("강원도")).isEqualTo("51");
        assertThat(PolicyRegions.ofSido("전라북도")).isEqualTo("52");
        assertThat(PolicyRegions.ofSido("어딘가")).isNull();
        assertThat(PolicyRegions.ofSido(null)).isNull();
    }

    @Test
    void 기관명이_시도와_시군구로_시작하면_그_시군구이고_시도만_알면_그_시도다() {
        assertThat(PolicyRegions.ofOrganization("서울특별시 마포구 복지정책과")).isEqualTo(only("11440"));
        assertThat(PolicyRegions.ofOrganization("경상남도 고성군")).isEqualTo(only("48820"));
        assertThat(PolicyRegions.ofOrganization("강원도 원주시청")).isEqualTo(only("51130"));
        assertThat(PolicyRegions.ofOrganization("전남광주통합특별시 광양시 보건소")).isEqualTo(only("12190"));
        assertThat(PolicyRegions.ofOrganization("광주광역시 북구")).isEqualTo(only("12300"));
        assertThat(PolicyRegions.ofOrganization("서울특별시")).isEqualTo(only("11"));
        assertThat(PolicyRegions.ofOrganization("서울특별시교육청")).isEqualTo(only("11"));
        assertThat(PolicyRegions.ofOrganization("서울특별시 청년정책과")).isEqualTo(only("11"));
        // 2026-07-01에 두 구로 나뉘어 없어진 인천 서구는 어느 구인지 몰라 시도까지만
        assertThat(PolicyRegions.ofOrganization("인천광역시 서구")).isEqualTo(only("28"));
        assertThat(PolicyRegions.ofOrganization("부산시")).isEqualTo(only("26"));
    }

    @Test
    void 구가_있는_시는_검색_칸에는_시도로_넓히고_대상_지역_전체에_그_시를_적는다() {
        assertThat(PolicyRegions.ofOrganization("경기도 수원시")).isEqualTo(new Target("41", "41110"));
        assertThat(PolicyRegions.ofOrganization("경기도 수원시 장안구")).isEqualTo(only("41111"));
        assertThat(PolicyRegions.ofNames("충청북도", "청주시")).isEqualTo(new Target("43", "43110"));
    }

    @Test
    void 이름으로_시도를_모르는_기관은_지역으로_보지_않는다() {
        // 이름만으로는 시도를 모르는 시군구(경기도 광주시·제주특별자치도 제주시 등)도 마찬가지다
        for (String organization : List.of("보건복지부", "서울대학교", "광주시", "마포구", " ")) {
            assertThat(PolicyRegions.ofOrganization(organization)).as(organization).isEqualTo(Target.NATIONWIDE);
        }
    }

    @Test
    void 시도와_시군구_이름의_대상_지역() {
        assertThat(PolicyRegions.ofNames("서울특별시", "강남구")).isEqualTo(only("11680"));
        assertThat(PolicyRegions.ofNames("서울특별시", null)).isEqualTo(only("11"));
        assertThat(PolicyRegions.ofNames("서울특별시", "모르는구")).isEqualTo(only("11"));
        assertThat(PolicyRegions.ofNames("세종특별자치시", "세종특별자치시")).isEqualTo(only("36"));
        assertThat(PolicyRegions.ofNames(null, "강남구")).isEqualTo(Target.NATIONWIDE);
    }

    @Test
    void 한_시도_안_여러_시군구는_검색_칸에는_시도이고_대상_지역_전체에_모두_적는다() {
        assertThat(PolicyRegions.ofCodes("11680, 11440", Target.NATIONWIDE)).isEqualTo(new Target("11", "11440,11680"));
        assertThat(PolicyRegions.ofCodes("12210,12240,12270,12300,12330", Target.NATIONWIDE))
                .isEqualTo(new Target("12", "12210,12240,12270,12300,12330"));
        // 한 시의 구가 모두 있으면 그 시다
        assertThat(PolicyRegions.ofCodes("41111,41113,41115,41117", Target.NATIONWIDE)).isEqualTo(new Target("41", "41110"));
        assertThat(PolicyRegions.ofCodes("41111,41113", Target.NATIONWIDE)).isEqualTo(new Target("41", "41111,41113"));
    }

    @Test
    void 한_시도의_시군구가_모두_있으면_그_시도_전역이다() {
        assertThat(PolicyRegions.ofCodes("50110,50130", Target.NATIONWIDE)).isEqualTo(only("50"));
        assertThat(PolicyRegions.ofCodes("31110,31140,31170,31200,31710", Target.NATIONWIDE)).isEqualTo(only("31"));
        assertThat(PolicyRegions.ofCodes("52000,52110", Target.NATIONWIDE)).isEqualTo(only("52"));
    }

    @Test
    void 인천은_개편되지_않은_일곱_곳이_모두_있으면_새_구가_빠져_있어도_인천_전역이다() {
        String unchanged = "28177,28185,28200,28237,28245,28710,28720";
        // 온통청년이 옛 목록을 바꾸면서 새로 생긴 영종구(28155)·서해구(28275)를 빠뜨린 모양
        assertThat(PolicyRegions.ofCodes("28125,28290," + unchanged, Target.NATIONWIDE)).isEqualTo(only("28"));
        assertThat(PolicyRegions.ofCodes("28110,28140,28260," + unchanged, Target.NATIONWIDE)).isEqualTo(only("28"));
        assertThat(PolicyRegions.ofCodes("28125", Target.NATIONWIDE)).isEqualTo(only("28125"));
        assertThat(PolicyRegions.ofCodes(unchanged, Target.NATIONWIDE)).isEqualTo(new Target("28", unchanged));
        assertThat(PolicyRegions.ofCodes("28140", Target.NATIONWIDE)).isEqualTo(only("28125")); // 옛 동구는 모두 제물포구
    }

    @Test
    void 여러_시도에_걸치면_검색_칸은_전국이고_대상_지역_전체에_모두_적는다() {
        assertThat(PolicyRegions.ofCodes("11440,50110,50130", Target.NATIONWIDE)).isEqualTo(new Target(null, "11440,50"));
        assertThat(PolicyRegions.ofCodes("11000,12000,26000,27000,28000,30000,31000,36110,41000,43000,44000,47000,48000,50000,"
                + "51000,52000", Target.NATIONWIDE)).isEqualTo(Target.NATIONWIDE);
    }

    @Test
    void 한_시도에서_한_곳만_빠졌으면_원천이_빠뜨린_것으로_보고_그_시도_전역이다() {
        // 온통청년의 충남 정책 약 100개에 서산시(44210)만 빠져 있다
        assertThat(PolicyRegions.ofCodes(allBut("44", "44210"), Target.NATIONWIDE)).isEqualTo(only("44"));
        // 두 곳 이상 빠졌거나(성남·고양을 뺀 경기도 정책), 시군구가 몇 안 되는 시도면 적힌 대로
        assertThat(PolicyRegions.ofCodes(allBut("41", "41130", "41280"), Target.NATIONWIDE).codes())
                .isEqualTo(allBut("41", "41130", "41280"));
        assertThat(PolicyRegions.ofCodes(allBut("30", "30110"), Target.NATIONWIDE))
                .isEqualTo(new Target("30", allBut("30", "30110")));
    }

    @Test
    void 대부분의_시도가_있으면_원천이_빠뜨린_것으로_보고_전국이다() {
        // 외교부 정책인데 경기도만 빠진 모양
        assertThat(PolicyRegions.ofCodes("11000,12000,26000,27000,28000,30000,31000,36110,43000,44000,47000,48000,50000,51000,"
                + "52000", Target.NATIONWIDE)).isEqualTo(Target.NATIONWIDE);
        assertThat(PolicyRegions.ofCodes("11000,12000,26000", Target.NATIONWIDE)).isEqualTo(new Target(null, "11,12,26"));
    }

    @Test
    void 빠진_곳이_주관기관의_지역이면_다른_지역_사람만_받는_정책이라_적힌_대로_담는다() {
        // 익산시의 전입 유치 정책
        assertThat(PolicyRegions.ofCodes(allBut("52", "52140"), PolicyRegions.ofOrganization("전북특별자치도 익산시")))
                .isEqualTo(new Target("52", allBut("52", "52140")));
        // 대구 밖에 사는 청년만 받는 대구시 정책
        assertThat(PolicyRegions.ofCodes("11000,12000,26000,28000,30000,31000,36110,41000,43000,44000,47000,48000,50000,51000,"
                + "52000", PolicyRegions.ofOrganization("대구광역시 청년정책과")))
                .isEqualTo(new Target(null, "11,12,26,28,30,31,36,41,43,44,47,48,50,51,52"));
    }

    @Test
    void 구가_있는_시의_앞자리는_그_시와_구에만_맞는다() {
        assertThat(PolicyRegions.prefixOf("41110")).isEqualTo("4111");
        assertThat(PolicyRegions.prefixOf("43740")).isEqualTo("43740"); // 영동군. 증평군(43745)과 앞 네 자리가 같다
        assertThat(PolicyRegions.cityOf("41111")).isEqualTo("41110");
        for (String sido : List.of("11", "12", "26", "27", "28", "30", "31", "36", "41", "43", "44", "47", "48", "50", "51", "52")) {
            Map<String, String> names = PolicyRegions.sigunguNames(sido);
            names.forEach((code, name) -> assertThat(names.keySet().stream().filter(it -> it.startsWith(PolicyRegions.prefixOf(code))))
                    .as(name)
                    .allMatch(it -> it.equals(code) || PolicyRegions.cityOf(it).equals(code)));
        }
    }

    /** 그 시도의 시군구 가운데 excluded만 뺀 코드 */
    private static String allBut(String sido, String... excluded) {
        return SigunguCodes.of(sido).stream().filter(code -> !List.of(excluded).contains(code)).collect(Collectors.joining(","));
    }

    private static Target only(String code) {
        return new Target(code, null);
    }

    @Test
    void 온통청년_지역_코드는_시군구_하나면_그_코드이고_한_시도_안이면_시도_코드다() {
        assertThat(PolicyRegions.ofCodes("11440", Target.NATIONWIDE).code()).isEqualTo("11440");
        assertThat(PolicyRegions.ofCodes("11440, 11680", Target.NATIONWIDE).code()).isEqualTo("11");
        assertThat(PolicyRegions.ofCodes("41000", Target.NATIONWIDE).code()).isEqualTo("41");
        assertThat(PolicyRegions.ofCodes("11000,11440", Target.NATIONWIDE).code()).isEqualTo("11");
        // 옛 강원(42)·전북(45) 코드는 지금 시도 전역으로
        assertThat(PolicyRegions.ofCodes("42110", Target.NATIONWIDE).code()).isEqualTo("51");
    }

    @Test
    void 온통청년_지역_코드가_여러_시도에_걸치면_전국이고_아는_코드가_없으면_다른_정보로_정한다() {
        assertThat(PolicyRegions.ofCodes("11440,26110", SEOUL).code()).isNull();
        assertThat(PolicyRegions.ofCodes("99999,abc", SEOUL)).isEqualTo(SEOUL);
        assertThat(PolicyRegions.ofCodes("", SEOUL)).isEqualTo(SEOUL);
        assertThat(PolicyRegions.ofCodes(null, Target.NATIONWIDE).code()).isNull();
    }

    @Test
    void 전남광주통합특별시는_새_이름과_옛_광주_전남_이름이_모두_새_시도_코드다() {
        for (String name : List.of("전남광주통합특별시", "전남광주", "광주광역시", "광주", "전라남도", "전남")) {
            assertThat(PolicyRegions.ofSido(name)).as(name).isEqualTo("12");
        }
        for (String organization : List.of("전남광주통합특별시교육청", "전남광주통합특별시청", "광주광역시교육청", "전라남도교육청")) {
            assertThat(PolicyRegions.ofOrganization(organization)).as(organization).isEqualTo(only("12"));
        }
    }

    @Test
    void 온통청년의_전남광주통합특별시_코드는_시군구_하나면_그_코드이고_여럿이면_시도_코드다() {
        assertThat(PolicyRegions.ofCodes("12300", Target.NATIONWIDE).code()).isEqualTo("12300");
        assertThat(PolicyRegions.ofCodes("12210,12240,12270,12300,12330", Target.NATIONWIDE).code()).isEqualTo("12");
        assertThat(PolicyRegions.ofCodes("12000", Target.NATIONWIDE).code()).isEqualTo("12");
        // 새 코드를 몰라 빼면 전북만의 정책이 되던 경우
        assertThat(PolicyRegions.ofCodes("12190,52110", Target.NATIONWIDE).code()).isNull();
        // 옛 코드는 같은 곳의 새 코드로
        assertThat(PolicyRegions.ofCodes("29170", Target.NATIONWIDE).code()).isEqualTo("12300");
        assertThat(PolicyRegions.ofCodes("29170,12300", Target.NATIONWIDE).code()).isEqualTo("12300");
        assertThat(PolicyRegions.ofCodes("29170,46230", Target.NATIONWIDE).code()).isEqualTo("12");
    }

    /** 행정표준코드관리시스템(code.go.kr) 법정동코드 조회의 옛 코드 → 새 코드. 27곳 모두 이름이 같은 시군구다. */
    @ParameterizedTest(name = "{0} {1} → {2}")
    @CsvSource({"동구,29110,12210", "서구,29140,12240", "남구,29155,12270", "북구,29170,12300", "광산구,29200,12330",
            "목포시,46110,12110", "여수시,46130,12130", "순천시,46150,12150", "나주시,46170,12170", "광양시,46230,12190",
            "담양군,46710,12710", "곡성군,46720,12720", "구례군,46730,12730", "고흥군,46770,12740", "보성군,46780,12750",
            "화순군,46790,12760", "장흥군,46800,12770", "강진군,46810,12780", "해남군,46820,12790", "영암군,46830,12800",
            "무안군,46840,12810", "함평군,46860,12820", "영광군,46870,12830", "장성군,46880,12840", "완도군,46890,12850",
            "진도군,46900,12860", "신안군,46910,12870"})
    void 옛_광주_전남_시군구_코드는_같은_곳의_새_코드로_맞춘다(String name, String old, String current) {
        assertThat(PolicyRegions.normalize(old)).isEqualTo(current);
        assertThat(PolicyRegions.normalize(current)).isEqualTo(current);
    }

    @Test
    void 옛_광주_전남_시도_코드는_새_시도_코드로_맞추고_새_이름으로_보여_준다() {
        assertThat(PolicyRegions.normalize("12")).isEqualTo("12");
        assertThat(PolicyRegions.normalize("29")).isEqualTo("12");
        assertThat(PolicyRegions.normalize("46")).isEqualTo("12");
        assertThat(PolicyRegions.normalize("46000")).isEqualTo("12");
        assertThat(PolicyRegions.normalize("29999")).isEqualTo("12"); // 대응표에 없는 옛 코드는 시도까지만
        assertThat(PolicyRegions.sidoName("12300")).isEqualTo("전남광주통합특별시");
        assertThat(PolicyRegions.sidoName("29")).isEqualTo("전남광주통합특별시");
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
