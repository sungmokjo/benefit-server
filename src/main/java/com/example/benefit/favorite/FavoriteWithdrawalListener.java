package com.example.benefit.favorite;

import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴 시 관심 정책 삭제 (API-026).
 */
@Component
public class FavoriteWithdrawalListener {

    private final FavoriteRepository favoriteRepository;

    public FavoriteWithdrawalListener(FavoriteRepository favoriteRepository) {
        this.favoriteRepository = favoriteRepository;
    }

    @EventListener
    @Transactional
    public void on(MemberWithdrawnEvent event) {
        favoriteRepository.deleteAllByMemberId(event.memberId());
    }
}
