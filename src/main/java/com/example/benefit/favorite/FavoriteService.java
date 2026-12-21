package com.example.benefit.favorite;

import com.example.benefit.common.response.PageMeta;
import com.example.benefit.favorite.dto.FavoriteList;
import com.example.benefit.favorite.dto.FavoriteSaveResponse;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 관심 정책 서비스 계약 (NTF-01, API-048~050).
 * 다른 목록 API는 PolicyCard.isFavorite를 채울 때 {@link #favoritePolicyIds}를 쓰면 된다.
 */
public interface FavoriteService {

    /** API-048: 관심 정책 목록. size 기본 20·최대 50. */
    ListPage list(Long memberId, FavoriteSort sort, int page, int size);

    /** API-049: 관심 정책 저장(멱등). 없는 정책이면 404 POLICY_NOT_FOUND. */
    FavoriteSaveResponse save(Long memberId, Long policyId);

    /** API-050: 관심 정책 해제(멱등). */
    void remove(Long memberId, Long policyId);

    /** 주어진 정책 중 회원이 저장한 정책 ID. */
    Set<Long> favoritePolicyIds(Long memberId, Collection<Long> policyIds);

    /** 회원이 저장한 관심 정책 ID 전체(캘린더 API-051용). */
    List<Long> policyIds(Long memberId);

    /** 회원이 저장한 관심 정책 수(대시보드용). */
    long count(Long memberId);

    record ListPage(FavoriteList list, PageMeta meta) {
    }
}
