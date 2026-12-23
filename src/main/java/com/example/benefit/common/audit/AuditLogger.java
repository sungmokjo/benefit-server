package com.example.benefit.common.audit;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 운영자 행위 감사 로그. 호출한 트랜잭션 안에서 쓰므로 행위가 롤백되면 로그도 남지 않는다.
 * 지우거나 고치는 기능은 두지 않는다.
 */
@Component
@RequiredArgsConstructor
public class AuditLogger {

    /** 운영자가 아니라 주기 작업이 한 일의 행위자 */
    public static final String SCHEDULER = "system:scheduler";

    private final AuditLogRepository auditLogRepository;
    private final Clock clock;

    public void log(String actor, AuditAction action, String targetType, String targetId, String detail) {
        auditLogRepository.save(AuditLog.of(actor, action, targetType, targetId, detail, LocalDateTime.now(clock)));
    }
}
