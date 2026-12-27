package com.example.benefit.domain.member.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.auth.repository.RefreshTokenRepository;
import com.example.benefit.domain.auth.service.ReauthService;
import com.example.benefit.domain.auth.support.SecureTokens;
import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.dto.WithdrawalRequest;
import com.example.benefit.domain.member.entity.WithdrawalFeedback;
import com.example.benefit.domain.member.entity.WithdrawalLog;
import com.example.benefit.domain.member.event.MemberWithdrawnEvent;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.member.repository.WithdrawalFeedbackRepository;
import com.example.benefit.domain.member.repository.WithdrawalLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * API-026 회원 탈퇴. 재인증 토큰을 확인한 뒤 서비스 데이터를 즉시 파기한다.
 * <ol>
 *     <li>{@link MemberWithdrawnEvent} 발행 → 각 도메인이 자기 회원 데이터를 지운다</li>
 *     <li>Refresh 토큰 삭제(모든 기기 로그아웃)</li>
 *     <li>회원 행 삭제</li>
 *     <li>파기 로그(사용자 해시·일시·범위)만 남긴다</li>
 * </ol>
 * 모두 한 트랜잭션이라 중간에 실패하면 아무것도 지워지지 않는다.
 * 탈퇴 후 같은 소셜 계정으로 다시 오면 새 회원으로 가입된다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawalService {

    static final String SCOPE = "회원 계정, 로그인 토큰, 회원 데이터 전체(MemberWithdrawnEvent 수신 도메인)";

    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final WithdrawalLogRepository withdrawalLogRepository;
    private final WithdrawalFeedbackRepository withdrawalFeedbackRepository;
    private final ReauthService reauthService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void withdraw(Long memberId, String reauthToken, WithdrawalRequest request) {
        // 저장하고 있는 요청이 끝난 다음에 지운다. 회원을 잠그는 저장과 서로 기다리다 탈퇴가 되돌려지지 않게 맨 먼저 잠근다
        memberRepository.lock(memberId);
        reauthService.requireValidToken(reauthToken, memberId);
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        String memberHash = SecureTokens.hash(member.getProvider().name() + ":" + member.getProviderId());

        eventPublisher.publishEvent(new MemberWithdrawnEvent(memberId));
        refreshTokenRepository.deleteAllByMemberId(memberId);
        memberRepository.delete(member);
        withdrawalLogRepository.save(new WithdrawalLog(memberHash, KstTime.now(), SCOPE));
        // 탈퇴 이유(선택)는 회원과 연결하지 않고 통계로만 남긴다
        if (request != null && request.reason() != null) {
            String detail = request.reasonDetail() == null || request.reasonDetail().isBlank()
                    ? null : request.reasonDetail().trim();
            withdrawalFeedbackRepository.save(new WithdrawalFeedback(request.reason(), detail, KstTime.now()));
        }
        log.info("회원 탈퇴 처리 완료 memberHash={}", memberHash.substring(0, 12));
    }
}
