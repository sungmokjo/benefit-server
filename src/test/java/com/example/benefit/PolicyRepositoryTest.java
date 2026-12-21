package com.example.benefit;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.policy.entity.AmountCycle;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.entity.PolicyType;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

/**
 * 정책 조회(Policy 엔티티·레포지토리) 검증.
 * <p>정책은 수집(DAT-01)이 채우고 서비스는 읽기만 하는 데이터라, 테스트 데이터는 SQL로 넣는다.
 */
@SpringBootTest
@Transactional
class PolicyRepositoryTest {

    @Autowired PolicyRepository policyRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void reads_apply_period_amount_and_updated_at() {
        insertScholarship(1024L);
        insertMonthlyRent(2051L);

        Policy scholarship = policyRepository.getById(1024L);
        assertThat(scholarship.getName()).isEqualTo("국가장학금 (2027학년도 1학기 1차)");
        assertThat(scholarship.getOrganization()).isEqualTo("한국장학재단");
        assertThat(scholarship.getPolicyType()).isEqualTo(PolicyType.SCHOLARSHIP);
        assertThat(scholarship.getApplyStartAt()).isEqualTo(LocalDateTime.of(2026, 11, 24, 9, 0));
        assertThat(scholarship.getApplyEndAt()).isEqualTo(LocalDateTime.of(2027, 1, 7, 18, 0));
        assertThat(scholarship.isApplyAlwaysOpen()).isFalse();
        assertThat(scholarship.getAmountValue()).isNull();
        assertThat(scholarship.getUpdatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 14, 20));

        Policy monthlyRent = policyRepository.getById(2051L);
        assertThat(monthlyRent.isApplyAlwaysOpen()).isTrue();
        assertThat(monthlyRent.getApplyStartAt()).isNull();
        assertThat(monthlyRent.getApplyEndAt()).isNull();
        assertThat(monthlyRent.getApplyPeriodText()).isEqualTo("상시 접수 (예산 소진 시 마감)");
        assertThat(monthlyRent.getAmountValue()).isEqualTo(200_000L);
        assertThat(monthlyRent.getAmountCycle()).isEqualTo(AmountCycle.MONTHLY);
        assertThat(monthlyRent.isAmountExact()).isFalse();
    }

    @Test
    void missing_policy_is_policy_not_found() {
        insertScholarship(1024L);

        assertThatThrownBy(() -> policyRepository.getById(9999L))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.POLICY_NOT_FOUND));
        assertThatThrownBy(() -> policyRepository.verifyExists(9999L))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.POLICY_NOT_FOUND));
        assertThatCode(() -> policyRepository.verifyExists(1024L)).doesNotThrowAnyException();
    }

    @Test
    void finds_only_requested_policies() {
        insertScholarship(1024L);
        insertMonthlyRent(2051L);
        insertMonthlyRent(3107L);

        assertThat(policyRepository.findByIdIn(List.of(1024L, 3107L, 9999L)))
                .extracting(Policy::getId)
                .containsExactlyInAnyOrder(1024L, 3107L);
        assertThat(policyRepository.findAll()).hasSize(3);
    }

    @Test
    void source_texts_skip_blank_fields_in_screen_order() {
        insertScholarship(1024L);

        assertThat(policyRepository.getById(1024L).sourceTexts()).containsExactly(
                entry("target", "대한민국 국적의 대학 재학생"),
                entry("supportContent", "등록금 지원"),
                entry("amountText", "학자금 지원구간에 따라 차등"),
                entry("supportPeriod", "2027학년도 1학기"));
    }

    private void insertScholarship(long id) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, organization, policy_type, apply_start_at, apply_end_at,
                                      apply_always_open, target_text, selection_criteria, support_content,
                                      amount_text, amount_exact, support_period_text, updated_at)
                VALUES (?, '국가장학금 (2027학년도 1학기 1차)', '한국장학재단', 'SCHOLARSHIP',
                        TIMESTAMP '2026-11-24 09:00:00', TIMESTAMP '2027-01-07 18:00:00',
                        FALSE, '  대한민국 국적의 대학 재학생  ', '   ', '등록금 지원',
                        '학자금 지원구간에 따라 차등', FALSE, '2027학년도 1학기', TIMESTAMP '2026-12-01 14:20:00')
                """, id);
    }

    private void insertMonthlyRent(long id) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, organization, policy_type, apply_always_open, apply_period_text,
                                      amount_text, amount_value, amount_cycle, amount_exact)
                VALUES (?, '청년 월세 지원 (예시)', '국토교통부', 'CASH', TRUE, '상시 접수 (예산 소진 시 마감)',
                        '월 최대 20만 원', 200000, 'MONTHLY', FALSE)
                """, id);
    }
}
