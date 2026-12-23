package com.example.benefit.domain.notice.dto;

import com.example.benefit.domain.notice.entity.NoticeCategory;
import java.util.List;

/** 공지 등록(API-133)과 수정(API-134) 요청에 공통으로 들어가는 내용. */
public interface AdminNoticeBody {

    String title();

    NoticeCategory category();

    String content();

    AdminNoticeLink link();

    List<Long> attachmentIds();

    Boolean pinned();
}
