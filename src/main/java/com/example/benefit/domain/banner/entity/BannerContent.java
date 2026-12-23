package com.example.benefit.domain.banner.entity;

import java.time.OffsetDateTime;

/**
 * 운영자가 등록·수정하는 배너 내용.
 *
 * @param linkUrl 누르면 이동할 주소. 없으면 null
 * @param startsAt null이면 바로 보인다
 * @param endsAt null이면 끝나지 않는다
 */
public record BannerContent(String title, Long imageFileId, String altText, String linkUrl, OffsetDateTime startsAt,
                            OffsetDateTime endsAt, boolean visible, int sortOrder) {
}
