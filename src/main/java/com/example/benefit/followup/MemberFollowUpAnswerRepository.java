package com.example.benefit.followup;

import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 보완 질문 응답 기록(member_followup_answers) 저장소. */
public interface MemberFollowUpAnswerRepository extends Repository<MemberFollowUpAnswer, Long> {

    MemberFollowUpAnswer save(MemberFollowUpAnswer answer);

    List<MemberFollowUpAnswer> findByMemberId(Long memberId);

    Optional<MemberFollowUpAnswer> findByMemberIdAndField(Long memberId, String field);

    void deleteByMemberIdAndFieldIn(Long memberId, Collection<String> fields);
}
