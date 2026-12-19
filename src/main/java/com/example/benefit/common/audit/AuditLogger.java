package com.example.benefit.common.audit;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 운영자 행위 감사 로그. 호출한 트랜잭션 안에서 쓰므로 행위가 롤백되면 로그도 남지 않는다.
 * 지우거나 고치는 기능은 두지 않는다.
 */
@Component
@RequiredArgsConstructor
public class AuditLogger {

    private final JdbcClient jdbcClient;
    private final Clock clock;

    public void log(String actor, AuditAction action, String targetType, String targetId, String detail) {
        jdbcClient.sql("""
                        INSERT INTO audit_logs (actor, action, target_type, target_id, detail, created_at)
                        VALUES (:actor, :action, :targetType, :targetId, :detail, :createdAt)
                        """)
                .param("actor", actor)
                .param("action", action.name())
                .param("targetType", targetType)
                .param("targetId", targetId)
                .param("detail", detail)
                .param("createdAt", LocalDateTime.now(clock))
                .update();
    }
}
