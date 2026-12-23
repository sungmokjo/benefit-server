package com.example.benefit.domain.notice.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.notice.dto.AdminNoticeCreateRequest;
import com.example.benefit.domain.notice.dto.AdminNoticeDetail;
import com.example.benefit.domain.notice.entity.NoticeCategory;
import com.example.benefit.domain.notice.entity.NoticeStatus;
import com.example.benefit.support.ApiTestSupport;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 오늘은 2026-12-17T10:00이다. */
class NoticePublishJobTest extends ApiTestSupport {

    @Autowired
    NoticeAdminService noticeAdminService;

    @Test
    void 예약_시각이_된_공지만_예약_시각으로_게시한다() {
        long due = schedule();
        moveScheduleTo(due, "2026-12-17T10:00:00+09:00");
        long notYet = schedule();
        moveScheduleTo(notYet, "2026-12-17T10:00:01+09:00");
        long deleted = schedule();
        moveScheduleTo(deleted, "2026-12-17T09:00:00+09:00");
        noticeAdminService.delete(deleted, "op_kim");

        new NoticePublishJob(noticeAdminService).publishDue();
        flushAndClear();

        AdminNoticeDetail published = noticeAdminService.get(due);
        assertThat(published.status()).isEqualTo(NoticeStatus.PUBLISHED);
        assertThat(published.publishedAt()).isEqualTo("2026-12-17T10:00:00+09:00");
        assertThat(published.scheduledAt()).isNull();
        assertThat(published.version()).isEqualTo(2);
        assertThat(noticeAdminService.get(notYet).status()).isEqualTo(NoticeStatus.SCHEDULED);
        assertThat(jdbcClient.sql("SELECT target_id, detail FROM audit_logs WHERE actor = 'system:scheduler'")
                .query((row, index) -> row.getString("target_id") + ": " + row.getString("detail")).list())
                .containsExactly(due + ": SCHEDULED -> PUBLISHED");
    }

    private long schedule() {
        return noticeAdminService.create(new AdminNoticeCreateRequest("예약 공지", NoticeCategory.INFO, "본문", null, null,
                false, NoticeStatus.SCHEDULED, OffsetDateTime.parse("2037-01-02T09:00:00+09:00")), null, "op_kim").noticeId();
    }

    /** 시각은 앱과 같은 방식(JPA)으로 넣는다. SQL로 직접 넣으면 MySQL에서 9시간 어긋난다. */
    private void moveScheduleTo(long noticeId, String time) {
        flushAndClear();
        entityManager.createQuery("UPDATE AdminNotice n SET n.scheduledAt = :time, n.publishedAt = :time WHERE n.id = :id")
                .setParameter("time", OffsetDateTime.parse(time))
                .setParameter("id", noticeId)
                .executeUpdate();
        entityManager.clear();
    }
}
