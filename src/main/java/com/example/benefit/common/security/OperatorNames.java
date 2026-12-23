package com.example.benefit.common.security;

import com.example.benefit.domain.member.entity.Member;
import com.example.benefit.domain.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 운영자 ID를 운영자 화면에 보여 줄 이름으로 바꾼다.
 * 운영자 계정(ADM-03)이 생기기 전까지는 관리자 권한을 받은 회원이 운영자라 회원 이름을 쓴다. 이름이 없으면 운영자 ID.
 */
@Component
@RequiredArgsConstructor
public class OperatorNames {

    /** 서비스를 만들 때 미리 넣어 둔 데이터의 등록자·승인자 */
    private static final String SEED = "seed";

    private final MemberRepository memberRepository;

    /** @param operator 운영자 ID. null이면 null */
    public String of(String operator) {
        if (SEED.equals(operator)) {
            return "시스템";
        }
        if (operator == null || !operator.matches("\\d{1,18}")) {
            return operator;
        }
        return memberRepository.findById(Long.valueOf(operator)).map(Member::getName).orElse(operator);
    }
}
