package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.Mockito.mock;

import com.example.benefit.domain.document.repository.DocumentMasterRepository;
import com.example.benefit.domain.document.repository.PolicyDocumentRepository;
import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 글에서 발급일과 성명을 찾는 규칙. 결과를 남기는 부분은 DocumentReviewApiTest가 확인한다. */
class DocumentReviewCheckerTest {

    @ParameterizedTest
    @ValueSource(strings = {"발급일: 2026.12.10", "발급일자 2026-12-10", "발행일 : 2026년 12월 10일", "발 급 일 시 2026/12/10 10:21",
            "발급일자: 2026, 12, 10", "위와 같이 증명합니다.\n2026년 12월 10일\n마포구청장"})
    void 발급일을_찾는다(String text) {
        assertThat(DocumentReviewChecker.issueDateOf("신청일 2026년 11월 1일\n" + text)).hasValue(LocalDate.of(2026, 12, 10));
    }

    @Test
    void 발급일이_없거나_없는_날짜면_찾지_못한_것으로_본다() {
        assertThat(DocumentReviewChecker.issueDateOf("생년월일 1990.01.01")).isEmpty();
        assertThat(DocumentReviewChecker.issueDateOf("발급일: 2026.13.45")).isEmpty();
    }

    @Test
    void 성명_뒤에_적힌_이름을_찾고_표의_제목은_이름으로_보지_않는다() {
        assertThat(DocumentReviewChecker.namesIn("성 명 : 홍길동\n성명(한자) 김 영 희(金英姬)")).containsExactlyInAnyOrder("홍길동", "김영희");
        assertThat(DocumentReviewChecker.namesIn("성명 주민등록번호 관계\n성명 생년월일\n성명 또는 서명")).isEmpty();
        assertThat(DocumentReviewChecker.namesIn(null)).isEmpty();
    }

    @Test
    void 두_서류에_같은_이름이_나오면_같은_사람의_서류로_본다() {
        String residentCopy = "세대주 성명 홍부모\n본인 홍부모 700101-1******\n자녀 홍길동 000101-3******";

        assertThat(DocumentReviewChecker.samePerson("성명: 홍길동", "성 명 홍 길 동")).hasValue(true);
        assertThat(DocumentReviewChecker.samePerson("성명: 홍길동", residentCopy)).as("등본의 세대원").hasValue(true);
        assertThat(DocumentReviewChecker.samePerson(residentCopy, "성명: 홍길동")).as("올린 순서가 바뀌어도 같다").hasValue(true);
        assertThat(DocumentReviewChecker.samePerson("성명: 홍길동", "성명: 김철수")).hasValue(false);
    }

    @Test
    void 견줄_이름이_없으면_알_수_없다() {
        assertThat(DocumentReviewChecker.samePerson("성명: 홍길동", "예금주가 적히지 않은 통장")).isEmpty();
        assertThat(DocumentReviewChecker.samePerson("이름을 못 읽은 서류", "성명: 홍길동")).isEmpty();
        assertThat(DocumentReviewChecker.samePerson("성명: 홍길동", null)).isEmpty();
    }

    static Stream<String> 빈칸이_많은_글() {
        return Stream.of("발급일" + " ".repeat(2_000) + "끝", "성명" + " ".repeat(60_000) + "끝", "\n".repeat(60_000) + "끝",
                "2026년" + " ".repeat(60_000) + "끝", "900101" + " ".repeat(60_000) + "끝", "1 ".repeat(60_000));
    }

    /** 회원이 올린 파일의 글이라, 어떤 글이든 검토하는 스레드를 오래 붙잡지 못해야 한다. */
    @ParameterizedTest
    @MethodSource("빈칸이_많은_글")
    void 빈칸이_아무리_많아도_금방_끝난다(String text) {
        DocumentReviewChecker checker = new DocumentReviewChecker(mock(PolicyDocumentRepository.class),
                mock(DocumentMasterRepository.class), mock(DocumentReviewRepository.class));
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 10, 0);

        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
            String masked = IdentifierMasker.mask(text).text();
            checker.check(new DocumentReviewChecker.Subject(1L, 1L, 1L, 1L, "졸업증명서", null, masked, 0, null, now));
            DocumentReviewChecker.issueDateOf(masked);
            DocumentReviewChecker.namesIn(masked);
        });
    }
}
