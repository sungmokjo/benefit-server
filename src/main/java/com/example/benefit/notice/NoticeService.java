package com.example.benefit.notice;

import com.example.benefit.common.response.PageMeta;
import com.example.benefit.notice.dto.NoticeDetail;
import com.example.benefit.notice.dto.NoticeSummary;

import java.util.List;

/**
 * 공지사항 서비스 계약.
 */
public interface NoticeService {

    /** API-120: 공지사항 목록(고정 공지 먼저, 최신순). */
    NoticePage list(int page, int size);

    /** API-121: 공지사항 상세. 없거나 게시 전이면 404. */
    NoticeDetail get(Long noticeId);

    /** 목록 본문과 페이지 메타. */
    record NoticePage(List<NoticeSummary> items, PageMeta meta) {
    }
}
