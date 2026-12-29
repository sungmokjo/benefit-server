package com.example.benefit.domain.collection.service;

import static com.example.benefit.domain.collection.entity.CollectionSource.BOKJIRO_LOCAL;
import static com.example.benefit.domain.collection.entity.CollectionSource.GOV24;
import static com.example.benefit.domain.collection.entity.CollectionSource.KOSAF;
import static com.example.benefit.domain.collection.entity.CollectionSource.YOUTH_CENTER;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.service.PolicyDuplicates.Row;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 이름은 배포 서버에 실제로 있던 정책에서 가져왔다. */
class PolicyDuplicatesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 29, 10, 0);

    @Test
    void 원천과_연도가_달라도_같은_정책을_하나로_묶고_본문에만_나오는_다른_정책은_묶지_않는다() {
        assertThat(find(
                row(1, GOV24, "부산청년 기쁨두배통장 안내", "부산광역시").modified("2026-07-29"),
                row(2, YOUTH_CENTER, "부산청년 기쁨두배통장", "부산광역시").period("2025-07-01", "2025-07-31"),
                row(3, YOUTH_CENTER, "부산 청년 자산형성 지원(부산청년 기쁨두배통장)", "부산광역시 청년산학국 청년정책과")
                        .period("2026-08-10", "2026-08-21"),
                row(4, YOUTH_CENTER, "부산 청년내일저축계좌", "부산광역시 사회복지국 복지정책과").period("2026-05-05", "2026-05-20")))
                .isEqualTo(Map.of(2L, 1L, 3L, 1L));
    }

    @ParameterizedTest
    @CsvSource({
            "정선군 출생아 양육비 지원, 정선군 출생아 양육비 지원사업",
            "2026년 경북 청년애꿈 수당, 경북 청년애꿈 수당",
            "저소득 한부모가족 난방비 지원, 저소득 한부모가족 난방비 지원 사업",
            "출산축하금 지원, 출산축하금",
            "'''26년 청년 이사비 지원', 청년 이사비 지원사업 모집 공고",
    })
    void 연도와_이름_끝의_흔한_말만_다르면_같은_정책이다(String gov24, String other) {
        assertThat(find(row(1, GOV24, gov24, "경상북도"), row(2, BOKJIRO_LOCAL, other, "경상북도"))).isEqualTo(Map.of(2L, 1L));
    }

    @ParameterizedTest
    @CsvSource({
            "10년 임대주택 공급, 50년 임대주택 공급",
            "마음건강상담소 1차 참여자 모집, 마음건강상담소 2차 참여자 모집",
            "국민취업지원제도(Ⅰ유형), 국민취업지원제도(Ⅱ유형)",
            "2030 청년 창업 지원, 청년 창업 지원",
            "청년 지원사업, 지원사업 안내",
            "출산장려금(첫째), 출산장려금",
            "행복 지원(의료비), 의료비 지원",
    })
    void 뜻이_다를_수_있는_이름은_묶지_않는다(String a, String b) {
        assertThat(find(row(1, GOV24, a, "경상북도"), row(2, YOUTH_CENTER, b, "경상북도"))).isEmpty();
    }

    @Test
    void 기관이나_지역이_다르면_묶지_않는다() {
        assertThat(find(row(1, GOV24, "출산장려금 지원", "경상북도 안동시"), row(2, BOKJIRO_LOCAL, "출산장려금", "경상북도 영주시"),
                row(3, BOKJIRO_LOCAL, "출산장려금", "경상북도"))).isEmpty();
        assertThat(find(row(1, YOUTH_CENTER, "청년도전지원사업", "고용노동부").region("26110"),
                row(2, YOUTH_CENTER, "청년도전지원사업", "고용노동부").region("26140"))).isEmpty();
        // 법인 종류나 부서 이름만으로는 어느 기관인지 알 수 없다
        assertThat(find(row(1, YOUTH_CENTER, "우수 장학생", "재단법인 가나장학회"), row(2, KOSAF, "우수 장학생", "재단법인 다라장학회"))).isEmpty();
        assertThat(find(row(1, YOUTH_CENTER, "청년인턴 사업", "청년정책과"), row(2, YOUTH_CENTER, "청년인턴", "청년정책과"))).isEmpty();
    }

    @Test
    void 통합한_시도의_정책은_옛_지역을_알_수_없어_이름이_똑같을_때만_묶는다() {
        String merged = "전남광주통합특별시";
        assertThat(find(row(1, YOUTH_CENTER, "2026년 청년도전지원사업", merged), row(2, YOUTH_CENTER, "청년 도전 지원", merged + " 청년교육국"),
                row(3, YOUTH_CENTER, "청년월세지원", merged).modified("2026-04-13"), row(4, YOUTH_CENTER, "청년월세 지원", merged).modified("2026-08-01")))
                .isEqualTo(Map.of(3L, 4L));
        assertThat(find(row(1, GOV24, "효도수당", merged + " 나주시"), row(2, BOKJIRO_LOCAL, "효도수당 지원", merged + " 나주시")))
                .isEqualTo(Map.of(2L, 1L));
    }

    @Test
    void 온통청년이_아닌_한_원천이_따로_둔_정책은_서로_다른_정책이다() {
        // 천안시 GOV24 두 건, 5·18 생활지원금(금액이 다르다)처럼 이름만 비슷한 정책
        assertThat(find(row(1, GOV24, "5.18민주유공자 생활지원금", "경기도"), row(2, GOV24, "5.18민주유공자 생활지원금 지원", "경기도"))).isEmpty();
        // 어느 쪽과 같은지 모르면 묶지 않고, 온통청년끼리만 묶는다
        assertThat(find(row(1, BOKJIRO_LOCAL, "여성장애인 가사도우미", "경기도"), row(2, BOKJIRO_LOCAL, "여성장애인 가사도우미 사업", "경기도"),
                row(3, GOV24, "여성장애인 가사도우미 지원", "경기도"),
                row(4, YOUTH_CENTER, "여성장애인 가사도우미", "경기도").modified("2025-01-01"),
                row(5, YOUTH_CENTER, "여성장애인 가사도우미", "경기도").modified("2026-01-01"))).isEqualTo(Map.of(4L, 5L));
        // 괄호 안 이름으로 이어도 마찬가지다
        assertThat(find(row(1, BOKJIRO_LOCAL, "국가유공자 및 보훈단체 지원(보훈예우수당 지원)", "서울특별시 중랑구"),
                row(2, BOKJIRO_LOCAL, "보훈예우수당 지원", "서울특별시 중랑구"))).isEmpty();
    }

    @Test
    void 신청할_수_있는_정책이_대표가_된다() {
        assertThat(find(row(1, GOV24, "청년 월세 지원", "국토교통부"),
                row(2, YOUTH_CENTER, "청년 월세 지원 사업", "국토교통부").period("2026-12-01", "2026-12-29"),
                row(3, YOUTH_CENTER, "2027년 청년 월세 지원", "국토교통부").period("2027-03-01", "2027-04-01")))
                .as("받는 중 > 모집 예정 > 기간 모름").isEqualTo(Map.of(1L, 2L, 3L, 2L));
        assertThat(find(row(1, GOV24, "청년 월세 지원", "국토교통부"),
                row(2, YOUTH_CENTER, "청년 월세 지원 사업", "국토교통부").period("2026-12-01", "2026-12-28")))
                .as("끝난 것보다는 기간을 모르는 것").isEqualTo(Map.of(2L, 1L));
    }

    @Test
    void 정부24에_적힌_최근_마감이_다른_원천의_상시나_모르는_기간보다_정확하다() {
        assertThat(find(row(1, YOUTH_CENTER, "청년내일저축계좌", "보건복지부").alwaysOpen().modified("2026-10-01"),
                row(2, BOKJIRO_LOCAL, "청년내일저축계좌", "보건복지부 자활정책과"),
                row(3, GOV24, "자산형성지원사업(청년내일저축계좌)", "보건복지부").period("2026-05-04", "2026-05-20")))
                .isEqualTo(Map.of(1L, 3L, 2L, 3L));
        assertThat(find(row(1, BOKJIRO_LOCAL, "인천 I-패스 사업", "인천광역시"),
                row(2, YOUTH_CENTER, "인천형 대중교통비 환급 지원(인천 i-패스)", "인천광역시").alwaysOpen()))
                .as("정부24가 없으면 상시가 기간을 모르는 것보다 낫다").isEqualTo(Map.of(1L, 2L));
        assertThat(find(row(1, GOV24, "출산축하금 지원", "경상북도").period("2025-01-01", "2025-12-01"),
                row(2, BOKJIRO_LOCAL, "출산축하금", "경상북도")))
                .as("마감한 지 1년이 넘은 글은 지금도 맞는지 알 수 없다").isEqualTo(Map.of(1L, 2L));
    }

    @Test
    void 온통청년이_해마다_올린_정책은_가장_최근_것이_대표다() {
        assertThat(find(
                row(1, YOUTH_CENTER, "충남 청년 뮤직 페스타", "충청남도").text("마감").modified("2026-01-01"),
                row(2, YOUTH_CENTER, "충남 청년 뮤직 페스타", "충청남도 문화체육관광국").period("2026-04-01", "2026-05-31"),
                row(3, YOUTH_CENTER, "2024 충남 청년 뮤직 페스타", "충청남도").modified("2025-02-01")))
                .isEqualTo(Map.of(1L, 2L, 3L, 2L));
    }

    private static Map<Long, Long> find(Builder... rows) {
        return PolicyDuplicates.find(List.of(rows).stream().map(Builder::build).toList(), NOW);
    }

    private static Builder row(long id, CollectionSource source, String name, String organization) {
        return new Builder(id, source, name, organization);
    }

    private static final class Builder {
        private final long id;
        private final CollectionSource source;
        private final String name;
        private final String organization;
        private String region;
        private LocalDateTime start;
        private LocalDateTime end;
        private boolean alwaysOpen;
        private String text;
        private LocalDateTime modified;

        private Builder(long id, CollectionSource source, String name, String organization) {
            this.id = id;
            this.source = source;
            this.name = name;
            this.organization = organization;
        }

        private Builder region(String code) {
            region = code;
            return this;
        }

        private Builder period(String from, String to) {
            start = LocalDate.parse(from).atStartOfDay();
            end = LocalDate.parse(to).atStartOfDay();
            return this;
        }

        private Builder alwaysOpen() {
            alwaysOpen = true;
            return this;
        }

        private Builder text(String periodText) {
            text = periodText;
            return this;
        }

        private Builder modified(String date) {
            modified = LocalDate.parse(date).atStartOfDay();
            return this;
        }

        private Row build() {
            return new Row(id, source, name, organization, region, start, end, alwaysOpen, text, modified);
        }
    }
}
