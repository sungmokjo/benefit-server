package com.example.benefit.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.support.ApiTestSupport;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.support.GeneratedKeyHolder;

/** 처리 기한(접수 후 10일)이 3일 안에 끝나거나 지난, 아직 처리하지 않은 요청만 운영 경보로 남는지 확인한다. */
class SuspensionDueCheckerTest extends ApiTestSupport {

    @Autowired
    SuspensionDueChecker checker;

    @Test
    void 기한이_가깝거나_지난_미처리_요청만_경보로_남긴다() {
        long fourDaysLeft = request("RECEIVED", NOW.minusDays(6));
        long threeDaysLeft = request("RECEIVED", NOW.minusDays(7));
        long overdue = request("RECEIVED", NOW.minusDays(11));
        long processed = request("COMPLETED", NOW.minusDays(11));

        checker.check();

        assertThat(auditLogs("PRIVACY_SUSPENSION_REQUEST", threeDaysLeft)).containsExactly("system:scheduler PRIVACY_SUSPENSION_DUE");
        assertThat(auditLogs("PRIVACY_SUSPENSION_REQUEST", overdue)).containsExactly("system:scheduler PRIVACY_SUSPENSION_DUE");
        assertThat(auditLogs("PRIVACY_SUSPENSION_REQUEST", fourDaysLeft)).isEmpty();
        assertThat(auditLogs("PRIVACY_SUSPENSION_REQUEST", processed)).isEmpty();
    }

    private long request(String status, LocalDateTime createdAt) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO privacy_suspension_requests (member_id, content, status, created_at, updated_at)
                        VALUES (77, '알림을 멈춰 주세요', :status, :createdAt, :createdAt)
                        """)
                .param("status", status)
                // 엔티티는 시점(OffsetDateTime)으로 읽으므로, 서버 시간대와 상관없이 한국 시각의 그 시점으로 넣는다
                .param("createdAt", Timestamp.from(createdAt.atZone(KoreanTime.ZONE).toInstant()))
                .update(key, "id");
        return key.getKey().longValue();
    }
}
