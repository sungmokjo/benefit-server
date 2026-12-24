package com.example.benefit.dashboard;

import com.example.benefit.application.ApplicationEntity;
import com.example.benefit.application.ApplicationRepository;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.dashboard.dto.DashboardResponse;
import com.example.benefit.onboarding.OnboardingStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 마이페이지 요약(API-059, MY-01) 집계 검증.
 */
@SpringBootTest
@Transactional
class DashboardServiceTest {

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private OnboardingStore onboardingStore;

    @Test
    void aggregates_application_status_and_onboarding_header_scoped_to_member() {
        long member = 10L;
        save(member, ApplicationStatus.PREPARING);
        save(member, ApplicationStatus.APPLIED);
        save(member, ApplicationStatus.APPLIED);
        save(member, ApplicationStatus.UNDER_REVIEW);
        save(member, ApplicationStatus.SELECTED);
        save(member, ApplicationStatus.NOT_SELECTED);
        save(member, ApplicationStatus.PAID);
        // 다른 회원 건은 집계에 섞이면 안 된다.
        save(99L, ApplicationStatus.APPLIED);

        onboardingStore.complete(member);

        DashboardResponse dashboard = dashboardService.getDashboard(member);

        assertThat(dashboard.onboardingStatus()).isEqualTo(OnboardingStatus.COMPLETED);
        assertThat(dashboard.segment()).isEqualTo(Segment.DEFAULT);
        assertThat(dashboard.segmentLabel()).isEqualTo(Segment.DEFAULT.label());

        DashboardResponse.ApplicationSummary applications = dashboard.applications();
        assertThat(applications.preparing()).isEqualTo(1);
        assertThat(applications.applied()).isEqualTo(2);
        assertThat(applications.underReview()).isEqualTo(1);
        // 선정 + 미선정 + 지급 완료 = 완료 3건.
        assertThat(applications.done()).isEqualTo(3);

        // 판정·관심 정책·서류가 없으면 0이다.
        assertThat(dashboard.matchedBenefitCount()).isZero();
        assertThat(dashboard.favoriteCount()).isZero();
        assertThat(dashboard.documentTodoCount()).isZero();
    }

    @Test
    void member_without_data_gets_zeroed_summary_and_not_started() {
        DashboardResponse dashboard = dashboardService.getDashboard(777L);

        assertThat(dashboard.onboardingStatus()).isEqualTo(OnboardingStatus.NOT_STARTED);
        assertThat(dashboard.segment()).isEqualTo(Segment.DEFAULT);
        assertThat(dashboard.applications().preparing()).isZero();
        assertThat(dashboard.applications().applied()).isZero();
        assertThat(dashboard.applications().underReview()).isZero();
        assertThat(dashboard.applications().done()).isZero();
    }

    private void save(long memberId, ApplicationStatus status) {
        applicationRepository.save(ApplicationEntity.create(memberId, 100L, status, null, null));
    }
}
