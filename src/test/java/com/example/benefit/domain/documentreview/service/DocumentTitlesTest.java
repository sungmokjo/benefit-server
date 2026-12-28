package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.Candidate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DocumentTitlesTest {

    private static final List<Candidate> CANDIDATES = List.of(
            new Candidate(1L, "주민등록등본"), new Candidate(2L, "주민등록초본"), new Candidate(3L, "재학증명서"),
            new Candidate(4L, "졸업증명서"), new Candidate(5L, "건강보험료 납부확인서"), new Candidate(6L, "통장 사본"),
            new Candidate(7L, "임대차계약서 사본"), new Candidate(8L, "진단서"));

    @ParameterizedTest
    @CsvSource({"주민등록표 (등본),주민등록등본", "재 학 증 명 서,재학증명서", "건강ㆍ장기요양보험료 납부확인서,건강보험료 납부확인서",
            "부동산임대차계약서,임대차계약서 사본", "진 단 서,진단서"})
    void 실제_서류에_적힌_제목으로_찾는다(String title, String expected) {
        assertThat(exact(title)).isEqualTo(Optional.of(expected));
    }

    @Test
    void 여권과_대신_내곤_하는_서류의_제목도_찾는다() {
        List<Candidate> candidates = List.of(new Candidate(1L, "신분증 사본"), new Candidate(2L, "졸업증명서"), new Candidate(3L, "장애인증명서"));

        assertThat(DocumentTitles.exact(List.of("여권 PASSPORT 대한민국 REPUBLIC OF KOREA"), candidates)).hasValue(candidates.get(0));
        assertThat(DocumentTitles.exact(List.of("졸업 예정 증명서"), candidates)).hasValue(candidates.get(1));
        assertThat(DocumentTitles.exact(List.of("졸 업 증 명 서"), candidates)).hasValue(candidates.get(1));
        assertThat(DocumentTitles.exact(List.of("장애인 등록증(복지카드)"), candidates)).hasValue(candidates.get(2));
        assertThat(DocumentTitles.exact(List.of("장애인 증명서"), candidates)).hasValue(candidates.get(2));
        assertThat(DocumentTitles.exact(List.of("신청서\n여권번호"), candidates)).isEmpty();
    }

    @Test
    void 제목이_없거나_둘_이상이면_알_수_없다() {
        assertThat(exact("안내문")).isEmpty();
        assertThat(exact("재학증명서, 졸업증명서 발급 안내")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"건강장기요양보험료 남부확인서,건강보험료 납부확인서", "주민등록표 등븐,주민등록등본", "재햑증명서,재학증명서"})
    void 사진에서_글자_하나를_비슷하게_잘못_읽어도_찾는다(String title, String expected) {
        assertThat(exact(title)).isEmpty();
        assertThat(similar(title)).isEqualTo(Optional.of(expected));
    }

    @Test
    void 다른_서류의_제목은_비슷해도_찾지_않는다() {
        assertThat(similar("재직증명서")).isEmpty();
        assertThat(similar("경력증명서")).isEmpty();
        assertThat(similar("전단지")).as("짧은 제목은 비슷한 것을 찾지 않는다").isEmpty();
    }

    private static Optional<String> exact(String head) {
        return DocumentTitles.exact(List.of("", head), CANDIDATES).map(Candidate::name);
    }

    private static Optional<String> similar(String head) {
        return DocumentTitles.similar(List.of("", head), CANDIDATES).map(Candidate::name);
    }
}
