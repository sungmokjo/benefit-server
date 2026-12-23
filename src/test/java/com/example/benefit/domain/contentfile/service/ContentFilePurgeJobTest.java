package com.example.benefit.domain.contentfile.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.banner.dto.AdminBannerCreateRequest;
import com.example.benefit.domain.banner.service.BannerAdminService;
import com.example.benefit.domain.notice.dto.AdminNoticeCreateRequest;
import com.example.benefit.domain.notice.dto.AdminNoticeUpdateRequest;
import com.example.benefit.domain.notice.entity.NoticeCategory;
import com.example.benefit.domain.notice.entity.NoticeStatus;
import com.example.benefit.domain.notice.service.NoticeAdminService;
import com.example.benefit.support.ApiTestSupport;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

/** 오늘은 2026-12-17T10:00이다. */
class ContentFilePurgeJobTest extends ApiTestSupport {

    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};

    @Autowired
    ContentFileService contentFileService;

    @Autowired
    NoticeAdminService noticeAdminService;

    @Autowired
    BannerAdminService bannerAdminService;

    @Test
    void 스물네_시간_동안_어디에도_연결되지_않은_파일만_지운다() {
        long expired = uploadedAt(NOW.minusHours(24));
        long recent = uploadedAt(NOW.minusHours(24).plusSeconds(1));
        long attached = uploadedAt(NOW.minusDays(30));
        long noticeId = createNotice(attached);
        long inDeletedNotice = uploadedAt(NOW.minusDays(30));
        noticeAdminService.delete(createNotice(inDeletedNotice), "op_kim");
        long bannerImage = uploadedAt(NOW.minusDays(30));
        createBanner(bannerImage);

        purge();
        assertThat(fileIds()).containsExactlyInAnyOrder(recent, attached, inDeletedNotice, bannerImage);
        assertThat(auditLogs("FILE", expired)).containsExactly("op_kim FILE_UPLOADED", "system:scheduler FILE_DELETED");

        // 공지에서 뺀 파일은 뺀 때부터 24시간을 센다
        noticeAdminService.update(noticeId, new AdminNoticeUpdateRequest("공지", NoticeCategory.INFO, "본문", null, null,
                false, 1L), "op_kim");
        purge();
        assertThat(fileIds()).contains(attached);
        unlinkedAt(attached, NOW.minusHours(24));
        purge();
        assertThat(fileIds()).doesNotContain(attached);
    }

    @Test
    void 지운_배너의_이미지도_24시간_뒤에_지운다() {
        long image = uploadedAt(NOW.minusDays(30));
        bannerAdminService.delete(createBanner(image), "op_kim");

        purge();
        assertThat(fileIds()).contains(image);
        unlinkedAt(image, NOW.minusHours(24));
        purge();
        assertThat(fileIds()).doesNotContain(image);
    }

    private void purge() {
        flushAndClear();
        new ContentFilePurgeJob(contentFileService).purge();
        flushAndClear();
    }

    private long uploadedAt(LocalDateTime time) {
        long fileId = contentFileService.upload(new MockMultipartFile("file", "a.png", "image/png", PNG), "op_kim").fileId();
        unlinkedAt(fileId, time);
        return fileId;
    }

    private void unlinkedAt(long fileId, LocalDateTime time) {
        jdbcClient.sql("UPDATE content_files SET unlinked_at = :time WHERE id = :id")
                .param("time", Timestamp.valueOf(time))
                .param("id", fileId)
                .update();
    }

    private long createNotice(long fileId) {
        return noticeAdminService.create(new AdminNoticeCreateRequest("공지", NoticeCategory.INFO, "본문", null,
                List.of(fileId), false, NoticeStatus.PUBLISHED, null), null, "op_kim").noticeId();
    }

    private long createBanner(long imageFileId) {
        return bannerAdminService.create(new AdminBannerCreateRequest("배너", imageFileId, "설명", null, null, null, true, 1),
                "op_kim").bannerId();
    }

    private List<Long> fileIds() {
        return jdbcClient.sql("SELECT id FROM content_files").query(Long.class).list();
    }
}
