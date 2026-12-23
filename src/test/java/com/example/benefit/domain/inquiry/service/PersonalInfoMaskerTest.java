package com.example.benefit.domain.inquiry.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 번호는 모두 형식만 맞춘 가상의 값이다. */
class PersonalInfoMaskerTest {

    @ParameterizedTest
    @ValueSource(strings = {
            // 전화번호
            "010-1234-5678", "01012345678", "010 1234 5678", "010.1234.5678", "011-123-4567", "010ㅡ1234ㅡ5678",
            "０１０－１２３４－５６７８", "010–1234–5678", "+82-10-1234-5678", "+82 10 1234 5678", "+82 (0)10-1234-5678",
            "02-123-4567", "02-1234-5678", "(02) 1234-5678", "02)123-4567", "031-123-4567", "070-1234-5678",
            "0507-1234-5678", "1588-1234",
            // 이메일
            "hong.gildong+1@example.com", "hong_gd@mail.example.co.kr", "hong ＠ example.com",
            // 주민등록번호
            "900101-1234567", "9001011234567", "900101 - 1234567", "900101-1******", "900101-1", "９００１０１－１２３４５６７",
            // 계좌번호
            "110-123-456789", "123456-78-901234", "1002-123-456789", "3333-01-1234567", "302-1234-5678-91",
            "302 1234-5678-91", "110123456789", "110 123 456789", "1234567890"
    })
    void 전화번호_이메일_주민등록번호_계좌번호를_가린다(String personalInfo) {
        assertThat(PersonalInfoMasker.mask(personalInfo)).isEqualTo("[가린 정보]");
        assertThat(PersonalInfoMasker.mask("연락처는" + personalInfo + "입니다")).isEqualTo("연락처는[가린 정보]입니다");
        assertThat(PersonalInfoMasker.mask("연락처: " + personalInfo + ", 확인 부탁드려요\n감사합니다"))
                .isEqualTo("연락처: [가린 정보], 확인 부탁드려요\n감사합니다");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "2026-12-24부터 2027-01-07까지 신청하나요?",
            "신청 기간이 2026-12-24 ~ 2026-12-31 인가요",
            "2026. 12. 24. 10:30에 신청했어요",
            "2026.12.24 2026.12.31 둘 중 언제인가요",
            "2026-12-24 10시에 신청하고 2026/12/25 9시에 확인했어요",
            "2026년 12월 24일 오전 10시",
            "월 소득이 1500-2000만원이고 재산은 35,000,000원이에요",
            "2025-2026년 지원 내역",
            "만 24세, 가구원 3명, 학자금 지원구간 8구간",
            "https://www.gov.kr/portal/rcvfvrSvc/dtlEx/149200005007 이 정책이 이상해요",
            "아동수당 정보가 잘못됐어요 @관리자",
            ""
    })
    void 날짜_금액_웹_주소는_남긴다(String text) {
        assertThat(PersonalInfoMasker.mask(text)).isEqualTo(text);
    }

    @Test
    void 한_글에_여러_개가_있어도_모두_가리고_나머지는_그대로_둔다() {
        assertThat(PersonalInfoMasker.mask("""
                2026-12-20에 신청했는데 지원금이 안 들어왔어요.
                이름: 홍길동 / 010-1234-5678 / hong@example.com
                신한 110-123-456789 2026-12-21 확인, 국민/123456-78-901234/홍길동
                주민번호 900101-1234567 010-9876-5432 10시 이후 연락 주세요
                """)).isEqualTo("""
                2026-12-20에 신청했는데 지원금이 안 들어왔어요.
                이름: 홍길동 / [가린 정보] / [가린 정보]
                신한 [가린 정보] 2026-12-21 확인, 국민/[가린 정보]/홍길동
                주민번호 [가린 정보] [가린 정보] 10시 이후 연락 주세요
                """);
    }

    /** 회원이 숫자만 길게 적은 문의도 운영자가 열 수 있어야 한다. */
    @Test
    void 아주_긴_글도_가린다() {
        assertThat(PersonalInfoMasker.mask("1".repeat(20_000))).isEqualTo("[가린 정보]");
        assertThat(PersonalInfoMasker.mask("1 - ".repeat(5_000) + "끝")).isEqualTo("[가린 정보] - 끝");
        assertThat(PersonalInfoMasker.mask("a@a" + ".a".repeat(10_000))).isEqualTo("[가린 정보]");
        assertThat(PersonalInfoMasker.mask("가@가" + ".가".repeat(10_000))).isEqualTo("가@가" + ".가".repeat(10_000));
        assertThat(PersonalInfoMasker.mask("a@가" + ".가".repeat(10_000))).isEqualTo("[가린 정보]");
    }

    @Test
    void 번호_뒤에_날짜를_붙여_써도_번호를_가린다() {
        assertThat(PersonalInfoMasker.mask("110-123-4567892026-12-21 입금")).isEqualTo("[가린 정보]2026-12-21 입금");
        assertThat(PersonalInfoMasker.mask("1101234567 1232026-12-21")).isEqualTo("[가린 정보]2026-12-21");
    }

    @Test
    void 도메인을_한글로_적은_이메일도_가린다() {
        assertThat(PersonalInfoMasker.mask("hong@네이버 로 보내 주세요")).isEqualTo("[가린 정보] 로 보내 주세요");
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-17T10:00:00+09:00, 2026-12-21T23:59:59+09:00", // 목 → 금, 월
            "2026-12-18T23:59:59+09:00, 2026-12-22T23:59:59+09:00", // 금 → 월, 화
            "2026-12-19T09:00:00+09:00, 2026-12-22T23:59:59+09:00", // 토 → 월, 화
            "2026-12-20T09:00:00+09:00, 2026-12-22T23:59:59+09:00", // 일 → 월, 화
            "2026-12-14T15:30:00Z, 2026-12-17T23:59:59+09:00"       // 한국 시간으로는 15일(화)
    })
    void 답변_기한은_접수_다음_날부터_평일_2일째의_끝이다(OffsetDateTime receivedAt, OffsetDateTime dueAt) {
        assertThat(AnswerDueDate.of(receivedAt)).isEqualTo(dueAt);
    }
}
