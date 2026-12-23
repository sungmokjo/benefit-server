package com.example.benefit.domain.banner.dto;

import java.time.OffsetDateTime;

/** 배너 등록(API-146)과 수정(API-147) 요청에 공통으로 들어가는 내용. */
public interface AdminBannerBody {

    String title();

    Long imageFileId();

    String altText();

    String linkUrl();

    OffsetDateTime startsAt();

    OffsetDateTime endsAt();

    Boolean visible();

    Integer sortOrder();
}
