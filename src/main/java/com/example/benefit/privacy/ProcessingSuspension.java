package com.example.benefit.privacy;

import org.springframework.stereotype.Component;

/**
 * 회원의 개인정보 처리가 정지됐는지 알려 준다(PRF-02). 운영자가 처리 정지 요청을 '처리 완료'로 바꾸면 정지되고,
 * 회원이 다시 켜면 풀린다. 정지 중에는 저장한 상황 정보로 판정·분류·추천하지 않는다.
 * 회원이 자기 정보를 보고 고치고 지우고 내려받는 일은 막지 않는다.
 */
@Component
public class ProcessingSuspension {

    private final PrivacySuspensionRequestRepository repository;

    public ProcessingSuspension(PrivacySuspensionRequestRepository repository) {
        this.repository = repository;
    }

    public boolean isActive(Long memberId) {
        return repository.existsByMemberIdAndStatusAndResumedAtIsNull(memberId, SuspensionRequestStatus.COMPLETED);
    }
}
