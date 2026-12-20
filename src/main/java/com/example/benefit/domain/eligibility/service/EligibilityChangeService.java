package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.domain.eligibility.dto.EligibilityChangesResponse;
import com.example.benefit.domain.eligibility.dto.EligibilityChangesResponse.Item;
import com.example.benefit.domain.eligibility.entity.ChangeDirection;
import com.example.benefit.domain.eligibility.repository.EligibilityChangeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/** 판정 변경 이력 조회(마이페이지 '최근 판정이 바뀐 정책'). 최근 30일, 최대 50건. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EligibilityChangeService {

    static final int WINDOW_DAYS = 30;
    static final int MAX_ITEMS = 50;
    /** 이보다 오래된 이력은 매일 갱신 때 지운다. */
    static final int RETENTION_DAYS = 90;

    private final EligibilityChangeRepository changeRepository;
    private final Clock clock;

    public EligibilityChangesResponse recentChanges(Long memberId) {
        LocalDateTime since = LocalDateTime.now(clock).minusDays(WINDOW_DAYS);
        return new EligibilityChangesResponse(changeRepository.findRecent(memberId, since, MAX_ITEMS).stream()
                .map(row -> new Item(row.policyId(), row.policyName(), row.organization(),
                        ChangeDirection.of(row.toStatus()), row.fromStatus(), row.fromStatus().label(),
                        row.toStatus(), row.toStatus().label(), row.reasonSentence(), row.triggerReason(),
                        KoreanTime.toOffset(row.changedAt())))
                .toList());
    }

    /** 보관 기간(90일)이 지난 이력을 지운다. */
    @Transactional
    public int purgeExpired() {
        return changeRepository.deleteOlderThan(LocalDateTime.now(clock).minusDays(RETENTION_DAYS));
    }
}
