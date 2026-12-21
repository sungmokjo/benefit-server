package com.example.benefit;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.application.ApplicationRepository;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.received.ReceivedBenefitEntity;
import com.example.benefit.received.ReceivedBenefitRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JPA 엔티티·리포지토리 영속화 검증 (MY-01/MY-02).
 * <p>전체 컨텍스트를 H2로 띄워 매핑·파생 쿼리·타임스탬프를 확인한다.
 */
@SpringBootTest
@Transactional
class MypagePersistenceTest {

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private ReceivedBenefitRepository receivedBenefitRepository;

    @Test
    void application_persists_with_enum_timestamps_and_member_scoping() {
        ApplicationEntity saved = applicationRepository.save(ApplicationEntity.create(
                10L, 100L, ApplicationStatus.APPLIED, LocalDate.of(2026, 1, 2), "메모"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();

        // 다른 회원 소유 건은 조회되지 않는다.
        applicationRepository.save(ApplicationEntity.create(
                99L, 200L, ApplicationStatus.PREPARING, null, null));

        assertThat(applicationRepository.countByMemberId(10L)).isEqualTo(1);
        assertThat(applicationRepository.findByMemberId(10L,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))))
                .singleElement()
                .satisfies(e -> {
                    assertThat(e.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
                    assertThat(e.getMemo()).isEqualTo("메모");
                });

        // 소유 검증 조회: 다른 회원 id로는 못 찾는다.
        assertThat(applicationRepository.findByIdAndMemberId(saved.getId(), 10L)).isPresent();
        assertThat(applicationRepository.findByIdAndMemberId(saved.getId(), 99L)).isEmpty();
    }

    @Test
    void application_patch_updates_only_non_null_fields() {
        ApplicationEntity saved = applicationRepository.save(ApplicationEntity.create(
                10L, 100L, ApplicationStatus.PREPARING, LocalDate.of(2026, 1, 1), "원본"));

        saved.applyPatch(ApplicationStatus.SELECTED, null, null);
        applicationRepository.saveAndFlush(saved);

        ApplicationEntity reloaded = applicationRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ApplicationStatus.SELECTED); // 변경됨
        assertThat(reloaded.getAppliedAt()).isEqualTo(LocalDate.of(2026, 1, 1)); // null → 유지
        assertThat(reloaded.getMemo()).isEqualTo("원본"); // null → 유지
    }

    @Test
    void received_benefit_ordered_desc_and_optional_policy() {
        receivedBenefitRepository.save(ReceivedBenefitEntity.create(
                10L, null, "직접 입력 혜택", 5_000L, LocalDate.of(2026, 1, 1), null));
        receivedBenefitRepository.save(ReceivedBenefitEntity.create(
                10L, 300L, "정책 혜택", 12_000L, LocalDate.of(2026, 3, 1), "메모"));

        List<ReceivedBenefitEntity> list =
                receivedBenefitRepository.findByMemberIdOrderByReceivedAtDescIdDesc(10L);

        assertThat(list).hasSize(2);
        assertThat(list.get(0).getReceivedAt()).isEqualTo(LocalDate.of(2026, 3, 1)); // 최근 수령 먼저
        assertThat(list.get(0).getPolicyId()).isEqualTo(300L);
        // policyId 없이 직접 추가한 건도 저장·조회된다.
        Optional<ReceivedBenefitEntity> directInput = list.stream()
                .filter(e -> e.getPolicyId() == null).findFirst();
        assertThat(directInput).isPresent();
        assertThat(directInput.get().getPolicyName()).isEqualTo("직접 입력 혜택");
        assertThat(list.stream().mapToLong(ReceivedBenefitEntity::getAmount).sum()).isEqualTo(17_000L);
    }
}
