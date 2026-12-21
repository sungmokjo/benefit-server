package com.example.benefit.banner;

import com.example.benefit.banner.dto.Banner;

import java.util.List;

/**
 * 배너 서비스 계약.
 */
public interface BannerService {

    /** API-122: 지금 노출 중인 배너. */
    List<Banner> visibleBanners();
}
