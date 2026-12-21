package com.example.benefit.banner;

import com.example.benefit.banner.dto.Banner;
import com.example.benefit.common.time.KstTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * {@link BannerService} JPA 구현체.
 */
@Service
@Transactional(readOnly = true)
public class BannerServiceImpl implements BannerService {

    private final BannerRepository repository;

    public BannerServiceImpl(BannerRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<Banner> visibleBanners() {
        return repository.findVisible(KstTime.now()).stream()
                .map(b -> new Banner(b.getId(), b.getTitle(), b.getImageUrl(), b.getLinkUrl()))
                .toList();
    }
}
