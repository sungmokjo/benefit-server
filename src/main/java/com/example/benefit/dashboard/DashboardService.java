package com.example.benefit.dashboard;

import com.example.benefit.application.ApplicationRepository;
import com.example.benefit.application.ApplicationRepository.StatusCount;
import com.example.benefit.benefit.BenefitService;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.segment.service.SegmentService;
import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.dashboard.dto.DashboardResponse;
import com.example.benefit.dashboard.dto.DashboardResponse.ApplicationSummary;
import com.example.benefit.domain.document.service.MyDocumentService;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.onboarding.OnboardingStore;
import com.example.benefit.onboarding.OnboardingStore.Header;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 마이페이지 요약 서비스 (API-059, MY-01).
 * <p>세그먼트는 {@link SegmentService}, 상황 입력 상태는 {@link OnboardingStore}, 신청 집계는 {@link ApplicationRepository},
 * 맞춤 혜택 수는 {@link BenefitService}, 관심 정책 수는 {@link FavoriteService}, 준비할 서류 수는 {@link MyDocumentService}에서 모은다.
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final OnboardingStore onboardingStore;
    private final ApplicationRepository applicationRepository;
    private final BenefitService benefitService;
    private final SegmentService segmentService;
    private final FavoriteService favoriteService;
    private final MyDocumentService documentService;

    public DashboardService(OnboardingStore onboardingStore,
                            ApplicationRepository applicationRepository,
                            BenefitService benefitService,
                            SegmentService segmentService,
                            FavoriteService favoriteService,
                            MyDocumentService documentService) {
        this.favoriteService = favoriteService;
        this.documentService = documentService;
        this.segmentService = segmentService;
        this.onboardingStore = onboardingStore;
        this.applicationRepository = applicationRepository;
        this.benefitService = benefitService;
    }

    public DashboardResponse getDashboard(Long memberId) {
        Header header = onboardingStore.header(memberId);
        Segment segment = segmentService.primary(memberId);

        return new DashboardResponse(
                segment,
                segment.label(),
                header.status(),
                (int) benefitService.count(memberId),
                (int) favoriteService.count(memberId),
                documentTodoCount(memberId),
                applicationSummary(memberId));
    }

    /** 아직 준비하지 않은 서류 수. 내게 필요하고 기관이 직접 확인하지 않는 것만, 여러 정책에 필요한 서류는 한 번만 센다. */
    private int documentTodoCount(Long memberId) {
        return (int) documentService.getMyDocuments(memberId, null).items().stream()
                .filter(item -> item.policies().stream()
                        .anyMatch(policy -> Boolean.TRUE.equals(policy.myNeed()) && !policy.govCheck() && !policy.checked()))
                .count();
    }

    /** 신청 이력을 상태별로 집계해 4개 버킷(준비/신청/심사/완료)으로 요약한다. */
    private ApplicationSummary applicationSummary(Long memberId) {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        List<StatusCount> rows = applicationRepository.countByMemberIdGroupByStatus(memberId);
        for (StatusCount row : rows) {
            counts.put(row.getStatus(), row.getCount());
        }

        int preparing = count(counts, ApplicationStatus.PREPARING);
        int applied = count(counts, ApplicationStatus.APPLIED);
        int underReview = count(counts, ApplicationStatus.UNDER_REVIEW);
        // 결과가 확정된 건(선정·미선정·지급 완료)은 "완료"로 묶는다.
        int done = count(counts, ApplicationStatus.SELECTED)
                + count(counts, ApplicationStatus.NOT_SELECTED)
                + count(counts, ApplicationStatus.PAID);

        return new ApplicationSummary(preparing, applied, underReview, done);
    }

    private static int count(Map<ApplicationStatus, Long> counts, ApplicationStatus status) {
        return counts.getOrDefault(status, 0L).intValue();
    }
}
