package com.example.benefit.privacy;

import com.example.benefit.common.audit.AuditAction;
import com.example.benefit.common.audit.AuditLogger;
import com.example.benefit.common.time.KstTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * 처리 기한이 {@value #WARN_DAYS}일 안에 끝나거나 지난, 아직 처리하지 않은 정지 요청을 운영 경보로 남긴다(PRF-02).
 * 운영 알림 채널이 아직 없어 수집 경보처럼 서버 오류 로그('[운영 경보]')와 감사 로그에 남긴다.
 */
@Component
public class SuspensionDueChecker {

    static final int WARN_DAYS = 3;

    private static final Logger log = LoggerFactory.getLogger(SuspensionDueChecker.class);

    private final PrivacySuspensionRequestRepository repository;
    private final AuditLogger auditLogger;
    private final Clock clock;

    public SuspensionDueChecker(PrivacySuspensionRequestRepository repository, AuditLogger auditLogger, Clock clock) {
        this.repository = repository;
        this.auditLogger = auditLogger;
        this.clock = clock;
    }

    public void check() {
        OffsetDateTime createdUntil = OffsetDateTime.now(clock).minusDays(PrivacySuspensionRequestEntity.DUE_DAYS - WARN_DAYS);
        for (PrivacySuspensionRequestEntity request : repository.findByStatusAndCreatedAtLessThanEqualOrderByCreatedAtAsc(
                SuspensionRequestStatus.RECEIVED, createdUntil)) {
            String detail = "처리 기한 " + KstTime.of(request.getDueAt());
            log.error("[운영 경보] 개인정보 처리 정지 요청 {}을 아직 처리하지 않았어요. {}", request.getId(), detail);
            auditLogger.log(AuditLogger.SCHEDULER, AuditAction.PRIVACY_SUSPENSION_DUE, PrivacySuspensionServiceImpl.AUDIT_TARGET,
                    request.getId().toString(), detail);
        }
    }
}
