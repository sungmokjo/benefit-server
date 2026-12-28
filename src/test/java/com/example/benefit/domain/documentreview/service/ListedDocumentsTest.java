package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 공고의 '그 밖의 서류' 문구에 적힌 이름으로 올린 서류를 알아보는 규칙. 문구는 실제 공고의 표기를 따랐다. */
class ListedDocumentsTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "지원신청서, 사업계획서, 사업자등록증, 국세 및 지방세 납세증명서 | 사업자등록증(일반과세자) | 사업자등록증",
            "사업신청서, 공급업체의 사업자 등록증 | 사 업 자 등 록 증 | 사업자등록증",
            "장학생 선발 신청서, 서약서, 자기소개서 | 자기소개서 | 자기소개서",
            "신청서, 급여소득자-재직증명서, 매매-주택구입 대출실행확인서 | 재 직 증 명 서 | 재직증명서",
            "기초생활수급자: 수급자 증명서 / 법정차상위계층: 차상위계층 확인서 | 국민기초생활 수급자 증명서 | 수급자 증명서",
            "신청서, 개인정보 수집·이용(제공) 동의서 | 개인정보 수집ㆍ이용 동의서 | 개인정보 수집·이용 동의서",
            "난임부부 시술비 지원 신청서, 건강보험증 사본(또는 건강보험자격확인서) | 건강보험 자격확인서 | 건강보험자격확인서",
            "신청서(시추가) | [별지 제1호 서식] 청년 월세 지원 신청서 | 신청서",
            "청년농 창업지원 신청서(별지 제1호 서식) | 청년농 창업지원 신청서 | 청년농 창업지원 신청서"
    })
    void 공고에_적힌_이름과_제목이_같은_서류를_찾는다(String source, String title, String expected) {
        assertThat(find(source, title + "\n성명 홍길동\n2026년 12월 10일")).hasValue(expected);
    }

    @Test
    void 사진에서_글자_하나를_비슷하게_잘못_읽어도_찾고_다른_서류는_찾지_않는다() {
        assertThat(find("신청서, 재직증명서", "재직증몀서\n성명 홍길동")).hasValue("재직증명서");
        assertThat(find("신청서, 재직증명서", "경력증명서\n성명 홍길동")).isEmpty();
        assertThat(find("신청서, 재산세 납세증명서", "지방세 납세증명서\n성명 홍길동")).as("이름이 길어도 자모 하나까지만 다르게 본다").isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"안내문\n재직증명서를 준비해 주세요", "홍길동\n010-1234-5678", "증명서\n성명 홍길동", ""})
    void 제목이_아니거나_이름이_분명하지_않으면_찾지_않는다(String text) {
        assertThat(find("재직증명서, 소득을 증명할 수 있는 증명서", text)).isEmpty();
        assertThat(ListedDocuments.find(List.of(text), null)).isEmpty();
    }

    @Test
    void 건강에_관한_서류_이름을_가려낸다() {
        assertThat(List.of("임신확인서", "산모수첩", "장애인등록증", "수술확인서", "난임부부 시술비 지원 신청서", "진료확인서", "장기요양인정서"))
                .allMatch(ListedDocuments::aboutHealth);
        assertThat(List.of("사업자등록증", "건강보험자격확인서", "재직증명서", "수급자 증명서")).noneMatch(ListedDocuments::aboutHealth);
    }

    private static java.util.Optional<String> find(String source, String text) {
        return ListedDocuments.find(List.of("", text), source);
    }
}
