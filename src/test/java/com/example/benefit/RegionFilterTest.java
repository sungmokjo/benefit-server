package com.example.benefit;

import com.example.benefit.benefit.PolicyService;
import com.example.benefit.benefit.PolicySort;
import com.example.benefit.benefit.dto.PolicySearchQuery;
import com.example.benefit.code.RegionCodeService;
import com.example.benefit.code.dto.RegionCode;
import com.example.benefit.common.dto.PolicyCard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 지역 필터(API-036)·지역 목록(API-014) 검증.
 * <p>시·도 코드를 넣으면 전국(region_code NULL)·해당 시도·그 안 시군구 정책이 함께 나온다.
 */
@SpringBootTest
@Transactional
class RegionFilterTest {

    @Autowired PolicyService policyService;
    @Autowired RegionCodeService regionCodeService;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void sido_code_includes_nationwide_that_sido_and_its_sigungu() {
        insert(1L, "전국 정책", null);       // 전국
        insert(2L, "서울 시도 정책", "11");   // 서울 시도 전역
        insert(3L, "강남구 정책", "11680");   // 서울 안 시군구
        insert(4L, "부산 정책", "26");        // 다른 시도
        insert(5L, "수원 장안구 정책", "41111"); // 다른 시도 시군구

        List<PolicyCard> result =
                policyService.search(region("11"), null, PolicySort.LATEST, 0, 20);

        assertThat(result).extracting(PolicyCard::policyId)
                .containsExactlyInAnyOrder(1L, 2L, 3L);
        assertThat(policyService.countSearch(region("11"))).isEqualTo(3);
    }

    @Test
    void sigungu_code_includes_nationwide_that_sigungu_and_its_parent_sido() {
        insert(10L, "전국 정책", null);
        insert(11L, "서울 시도 정책", "11");
        insert(12L, "강남구 정책", "11680");
        insert(13L, "종로구 정책", "11110");

        List<PolicyCard> result =
                policyService.search(region("11680"), null, PolicySort.LATEST, 0, 20);

        // 전국 + 강남구(본인) + 상위 시도(서울 전역). 종로구는 제외.
        assertThat(result).extracting(PolicyCard::policyId)
                .containsExactlyInAnyOrder(10L, 11L, 12L);
    }

    @Test
    void no_region_code_returns_everything() {
        insert(20L, "전국 정책", null);
        insert(21L, "서울 정책", "11");

        assertThat(policyService.search(region(null), null, PolicySort.LATEST, 0, 20))
                .extracting(PolicyCard::policyId).containsExactlyInAnyOrder(20L, 21L);
    }

    @Test
    void regions_list_has_all_sido_and_sigungu() {
        List<RegionCode> regions = regionCodeService.getRegions();

        assertThat(regions).hasSize(16);
        assertThat(regions).extracting(RegionCode::code)
                .contains("11", "26", "41", "50") // 서울·부산·경기·제주
                .contains("51", "52")             // 강원·전북은 특별자치도 전환 코드
                .contains("12")                   // 전남광주통합특별시(2026-07-01)
                .doesNotContain("42", "45", "29", "46"); // 옛 코드는 쓰지 않는다
        assertThat(regions.stream().mapToInt(r -> r.children().size()).sum()).isEqualTo(256);
        assertThat(regions).allSatisfy(r -> assertThat(r.children()).isNotEmpty()
                .allSatisfy(c -> assertThat(c.code()).hasSize(5).startsWith(r.code())));

        // 프론트가 거주지 저장 시 children에서 시·군·구 코드를 찾으므로 대표 구는 남겨 둔다.
        RegionCode seoul = regions.stream().filter(r -> r.code().equals("11")).findFirst().orElseThrow();
        assertThat(seoul.children()).extracting(RegionCode::code).contains("11680"); // 강남구
        assertThat(children(regions, "12")).extracting(RegionCode::name).contains("서구", "순천시", "광산구");
        assertThat(children(regions, "28")).extracting(RegionCode::name).contains("제물포구", "검단구");
        assertThat(children(regions, "41")).extracting(RegionCode::name).contains("수원시 장안구", "화성시 동탄구");
        assertThat(children(regions, "27")).extracting(RegionCode::name).contains("군위군");
    }

    private static List<RegionCode> children(List<RegionCode> regions, String sido) {
        return regions.stream().filter(r -> r.code().equals(sido)).findFirst().orElseThrow().children();
    }

    private static PolicySearchQuery region(String regionCode) {
        return new PolicySearchQuery(null, null, null, regionCode, null);
    }

    private void insert(long id, String name, String regionCode) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, region_code, apply_always_open, amount_exact,
                                      created_at, updated_at)
                VALUES (?, ?, ?, TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, name, regionCode);
    }
}
