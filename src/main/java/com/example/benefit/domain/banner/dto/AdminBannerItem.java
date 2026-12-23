package com.example.benefit.domain.banner.dto;

import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.banner.entity.AdminBanner;
import java.time.OffsetDateTime;

/**
 * API-145~147 배너 한 건.
 *
 * @param imageFileId 파일을 올리지 않고 넣은 예전 배너면 null
 * @param imageUrl 이미지를 여는 주소. 올린 이미지는 /api/v1/files/{fileId} 경로라 API 서버 주소를 앞에 붙여 쓴다
 * @param linkUrl 누르면 이동할 곳. 없으면 null
 * @param startsAt 이때부터 보인다. null이면 제한 없음
 * @param endsAt 이때까지 보인다. null이면 제한 없음
 * @param sortOrder 작을수록 먼저 보인다
 * @param version 수정 요청에 보낼 값
 */
public record AdminBannerItem(
        Long bannerId,
        String title,
        Long imageFileId,
        String imageUrl,
        String altText,
        String linkUrl,
        OffsetDateTime startsAt,
        OffsetDateTime endsAt,
        boolean visible,
        int sortOrder,
        OffsetDateTime updatedAt,
        long version) {

    public static AdminBannerItem from(AdminBanner banner) {
        return new AdminBannerItem(banner.getId(), banner.getTitle(), banner.getImageFileId(), banner.getImageUrl(),
                banner.getAltText(), banner.getLinkUrl(), KstTime.of(banner.getStartsAt()),
                KstTime.of(banner.getEndsAt()), banner.isVisible(), banner.getSortOrder(),
                KstTime.of(banner.getUpdatedAt()), banner.getVersion());
    }
}
