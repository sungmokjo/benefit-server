package com.example.benefit.domain.member.event;

/**
 * 회원 탈퇴 이벤트 (API-026, PRF-02).
 * <p>회원 행을 지우기 직전, 같은 트랜잭션 안에서 동기로 발행된다.
 * 회원 데이터를 가진 도메인은 {@code @EventListener}로 받아 자기 데이터를 지운다
 * (예: 상황 입력·동의·관심 정책·신청 이력·수령 혜택·알림 예약).
 * 리스너에서 예외가 나면 탈퇴 전체가 롤백된다.
 * 탈퇴와 겹친 요청이 데이터를 남기면 회원 행이 없는 상태로 다시 발행되므로, 여러 번 받아도 괜찮아야 한다.
 *
 * <pre>{@code
 * @EventListener
 * public void on(MemberWithdrawnEvent event) {
 *     repository.deleteByMemberId(event.memberId());
 * }
 * }</pre>
 */
public record MemberWithdrawnEvent(Long memberId) {
}
