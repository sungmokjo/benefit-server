package com.example.benefit.privacy.export;

import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** 내보내기: 회원 정보. */
@Component
class AccountExportSection implements PrivacyExportSection {

    private final MemberRepository memberRepository;

    AccountExportSection(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    public record Account(String socialProvider, String name, String email, String birthYearMonth, Instant joinedAt) {
    }

    @Override
    public String name() {
        return "account";
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public Object export(Long memberId) {
        return memberRepository.findById(memberId)
                .map(m -> new Account(String.valueOf(m.getProvider()), m.getName(), m.getEmail(),
                        m.getBirthYearMonth(), m.getCreatedAt()))
                .orElse(null);
    }
}
