package com.example.benefit.domain.memberpolicy;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.application.ApplicationRepository;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.received.ReceivedBenefitEntity;
import com.example.benefit.received.ReceivedBenefitRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 관심 정책·신청 이력·수령 혜택을 판정·비교 기능에 넘기는 MemberPolicyListReader 구현.
 */
@SpringBootTest
@Transactional
class MemberPolicyListReaderTest {

    private static final long MEMBER = 41L;

    @Autowired MemberPolicyListReader reader;
    @Autowired FavoriteService favoriteService;
    @Autowired ApplicationRepository applicationRepository;
    @Autowired ReceivedBenefitRepository receivedBenefitRepository;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;

    @Test
    void favorites_in_saved_order() {
        for (long id = 1; id <= 3; id++) {
            insertPolicy(id);
        }
        favoriteService.save(MEMBER, 3L);
        favoriteService.save(MEMBER, 1L);
        favoriteService.save(MEMBER, 2L);
        entityManager.flush();
        jdbcTemplate.update("UPDATE favorites SET saved_at = ? WHERE policy_id = 3", LocalDateTime.now().minusDays(3));
        jdbcTemplate.update("UPDATE favorites SET saved_at = ? WHERE policy_id = 1", LocalDateTime.now().minusDays(2));
        jdbcTemplate.update("UPDATE favorites SET saved_at = ? WHERE policy_id = 2", LocalDateTime.now().minusDays(1));
        entityManager.clear();

        assertThat(reader.favoritePolicyIds(MEMBER)).containsExactly(3L, 1L, 2L);
        assertThat(reader.favoritePolicyIds(99L)).isEmpty();
    }

    @Test
    void tracked_policies_map_application_status_and_received_benefits() {
        applicationRepository.save(ApplicationEntity.create(MEMBER, 10L, ApplicationStatus.PREPARING, null, null));
        applicationRepository.save(ApplicationEntity.create(MEMBER, 11L, ApplicationStatus.UNDER_REVIEW, null, null));
        applicationRepository.save(ApplicationEntity.create(MEMBER, 12L, ApplicationStatus.PAID, null, null));
        applicationRepository.save(ApplicationEntity.create(MEMBER, 13L, ApplicationStatus.NOT_SELECTED, null, null));
        applicationRepository.save(ApplicationEntity.create(MEMBER, 14L, ApplicationStatus.APPLIED, null, null));
        receivedBenefitRepository.save(ReceivedBenefitEntity.create(MEMBER, 14L, "정책14", 100_000L, LocalDate.of(2026, 11, 1), null));
        receivedBenefitRepository.save(ReceivedBenefitEntity.create(MEMBER, null, "직접 입력 혜택", 50_000L, LocalDate.of(2026, 10, 1), null));

        assertThat(reader.trackedPolicies(MEMBER))
                .extracting(TrackedPolicy::policyId, TrackedPolicy::origin)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(10L, PolicyOrigin.APPLYING),
                        org.assertj.core.groups.Tuple.tuple(11L, PolicyOrigin.APPLYING),
                        org.assertj.core.groups.Tuple.tuple(12L, PolicyOrigin.RECEIVING),
                        org.assertj.core.groups.Tuple.tuple(14L, PolicyOrigin.RECEIVING));
        assertThat(reader.trackedPolicies(99L)).isEmpty();
    }

    @Test
    void names_of_received_benefits_without_a_policy() {
        receive(14L, "정책14");
        receive(null, "교내 장학금");
        receive(null, " 동네 장학금 ");
        receive(null, "교내 장학금");
        receive(null, " ");
        receive(null, null);

        assertThat(reader.receivedNames(MEMBER)).containsExactly("교내 장학금", "동네 장학금");
        assertThat(reader.receivedNames(99L)).isEmpty();
    }

    @Test
    void only_the_latest_names_are_used_when_there_are_too_many() {
        for (int i = 1; i <= 25; i++) {
            receive(null, "지원 " + i);
        }

        assertThat(reader.receivedNames(MEMBER)).hasSize(20).startsWith("지원 25").endsWith("지원 6");
    }

    private void receive(Long policyId, String name) {
        receivedBenefitRepository.save(ReceivedBenefitEntity.create(MEMBER, policyId, name, null, null, null));
    }

    private void insertPolicy(long id) {
        jdbcTemplate.update("""
                INSERT INTO policies (id, name, apply_always_open, amount_exact, updated_at)
                VALUES (?, ?, TRUE, FALSE, ?)
                """, id, "정책" + id, KstTime.now().toLocalDateTime());
    }
}
