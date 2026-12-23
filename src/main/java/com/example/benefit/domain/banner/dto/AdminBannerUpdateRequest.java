package com.example.benefit.domain.banner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/**
 * API-147 배너 수정 요청. 보낸 내용으로 통째로 바꾼다.
 *
 * @param imageFileId 올린 이미지(API-138)의 fileId. JPG·PNG만 쓸 수 있다
 * @param altText 이미지를 못 보는 사람에게 읽어 줄 설명
 * @param linkUrl 누르면 이동할 곳. https:// 주소나 서비스 안의 경로(/로 시작). 선택
 * @param startsAt 이때부터 보인다. 빼면 바로
 * @param endsAt 이때까지 보인다. startsAt보다 뒤여야 한다(2037년까지). 끝없이 보이려면 뺀다
 * @param visible 회원에게 보일지. false면 기간 안이어도 보이지 않는다
 * @param sortOrder 작을수록 먼저 보인다
 * @param version 조회할 때 받은 version
 */
public record AdminBannerUpdateRequest(
        @NotBlank @Size(max = 100) String title,
        @NotNull Long imageFileId,
        @NotBlank @Size(max = 200) String altText,
        @Size(max = 1000) String linkUrl,
        OffsetDateTime startsAt,
        OffsetDateTime endsAt,
        @NotNull Boolean visible,
        @NotNull Integer sortOrder,
        @NotNull Long version) implements AdminBannerBody {
}
