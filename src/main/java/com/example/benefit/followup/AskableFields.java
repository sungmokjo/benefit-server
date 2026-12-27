package com.example.benefit.followup;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * 지금 회원에게 물을 수 있는 프로필 항목 (ONB-04): 보완 질문이 있고, 최근 30일 안에 답하지 않은 것.
 *
 * <p>판정('추가 정보 확인 필요')과 질문 목록이 함께 쓴다. 기준이 서로 다르면 추가 정보를 청해 놓고
 * '정보 더 입력하기'를 눌렀을 때 빈 창이 열린다.
 */
@Component
public class AskableFields {

    private static final int RE_ASK_SUPPRESS_DAYS = 30;

    private final MemberFollowUpAnswerRepository answerRepository;
    private final FollowUpQuestionCatalog catalog;
    private final Clock clock;

    public AskableFields(MemberFollowUpAnswerRepository answerRepository, FollowUpQuestionCatalog catalog, Clock clock) {
        this.answerRepository = answerRepository;
        this.catalog = catalog;
        this.clock = clock;
    }

    public Set<String> of(Long memberId) {
        LocalDateTime recentSince = LocalDateTime.now(clock).minusDays(RE_ASK_SUPPRESS_DAYS);
        Set<String> fields = new HashSet<>(catalog.fields());
        answerRepository.findByMemberId(memberId).stream()
                .filter(answer -> answer.getAnsweredAt().isAfter(recentSince))
                .map(MemberFollowUpAnswer::getField)
                .forEach(fields::remove);
        return fields;
    }
}
