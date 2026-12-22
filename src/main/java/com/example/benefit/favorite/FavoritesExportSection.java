package com.example.benefit.favorite;

import com.example.benefit.privacy.export.PrivacyExportSection;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Comparator;

/** 개인정보 내보내기(API-023): 관심 정책. */
@Component
class FavoritesExportSection implements PrivacyExportSection {

    private final FavoriteRepository favoriteRepository;

    FavoritesExportSection(FavoriteRepository favoriteRepository) {
        this.favoriteRepository = favoriteRepository;
    }

    public record Favorite(Long policyId, String policyName, OffsetDateTime savedAt) {
    }

    @Override
    public String name() {
        return "favorites";
    }

    @Override
    public int order() {
        return 40;
    }

    @Override
    public Object export(Long memberId) {
        return favoriteRepository.findByMemberId(memberId).stream()
                .sorted(Comparator.comparing(FavoriteEntity::getSavedAt))
                .map(f -> new Favorite(f.getPolicyId(), f.getPolicyName(), f.getSavedAt()))
                .toList();
    }
}
