package com.example.benefit;

import com.example.benefit.benefit.PolicyService;
import com.example.benefit.benefit.PolicySort;
import com.example.benefit.benefit.dto.PolicySearchQuery;
import com.example.benefit.code.RegionCodeService;
import com.example.benefit.code.dto.RegionCode;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.domain.collection.service.PolicyRegions;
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
    void regions_list_has_16_current_sido() {
        List<RegionCode> regions = regionCodeService.getRegions();

        assertThat(regions).hasSize(16);
        assertThat(regions).extracting(RegionCode::code)
                .contains("11", "26", "41", "50") // 서울·부산·경기·제주
                .contains("51", "52")             // 강원·전북은 특별자치도 전환 코드
                .doesNotContain("42", "45")       // 옛 코드는 쓰지 않는다
                .doesNotContain("29", "46");      // 광주·전남은 전남광주통합특별시(12)가 됐다
        assertThat(sido("12").name()).isEqualTo("전남광주통합특별시");
    }

    @Test
    void regions_list_has_every_sigungu() {
        // 프론트가 거주지 저장 시 children에서 시·군·구 이름으로 코드를 찾는다. 이름이 없으면 저장하지 못한다.
        assertThat(sido("12").children()).hasSize(27)
                .contains(new RegionCode("12300", "북구", null), new RegionCode("12110", "목포시", null));
        assertThat(sido("11").children()).hasSize(25).extracting(RegionCode::code).contains("11110", "11680");
        // 구가 있는 시는 시와 구가 모두 있다. '수원시 장안구'로 이미 저장한 회원도 이름이 보여야 한다.
        assertThat(sido("41").children())
                .contains(new RegionCode("41110", "수원시", null), new RegionCode("41111", "수원시 장안구", null));
        // 세종은 시·군·구가 없다. 프론트는 children이 없을 때만 '전체'를 시·도 코드로 저장한다.
        assertThat(sido("36").children()).isNull();
    }

    @Test
    void regions_list_uses_the_codes_that_collection_stores() {
        // 목록 코드가 수집(policies.region_code)이나 자격 판정이 쓰는 코드와 다르면 그 지역 정책이 빠진다.
        for (RegionCode sido : regionCodeService.getRegions()) {
            assertThat(PolicyRegions.normalize(sido.code())).isEqualTo(sido.code());
            assertThat(PolicyRegions.sidoName(sido.code())).isEqualTo(sido.name());
            for (RegionCode sigungu : sido.children() == null ? List.<RegionCode>of() : sido.children()) {
                assertThat(sigungu.code()).startsWith(sido.code());
                assertThat(PolicyRegions.normalize(sigungu.code())).isEqualTo(sigungu.code());
            }
        }
    }

    @Test
    void merged_sido_in_the_list_finds_policies_collected_under_old_and_new_names() {
        insert(30L, "옛 이름 정책", PolicyRegions.ofOrganization("전라남도 목포시").code());
        insert(31L, "새 이름 정책", PolicyRegions.ofOrganization("전남광주통합특별시").code());
        insert(32L, "대전 정책", "30");

        assertThat(policyService.search(region(sido("12").code()), null, PolicySort.LATEST, 0, 20))
                .extracting(PolicyCard::policyId).containsExactlyInAnyOrder(30L, 31L);
    }

    private RegionCode sido(String code) {
        return regionCodeService.getRegions().stream()
                .filter(region -> region.code().equals(code)).findFirst().orElseThrow();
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
