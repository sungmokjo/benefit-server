package com.example.benefit.benefit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** 받은 지원을 고를 때처럼 정책 이름으로 찾는 검색(API-036, nameOnly). */
class PolicyNameSearchTest extends ApiTestSupport {

    @Test
    void 본문에만_나오는_정책은_빼고_이름이_가까운_순서로_준다() throws Exception {
        insertPolicyWithTexts("청년 인턴 사업", "실업급여 수급자 제외", null, null);
        insertPolicy("우수학생 국가장학금 지원");
        insertPolicy("국가장학금 지원");
        insertPolicy("국가장학금");
        insertPolicyWithTexts("푸른장학금", "국가장학금 수혜자 제외", null, null);

        assertThat(names("국가장학금")).containsExactly("국가장학금", "국가장학금 지원", "우수학생 국가장학금 지원");
        mockMvc.perform(get("/api/v1/policies").param("keyword", "국가장학금").param("nameOnly", "true").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(3));
        // 지금까지의 검색은 그대로 본문도 본다
        mockMvc.perform(get("/api/v1/policies").param("keyword", "국가장학금"))
                .andExpect(jsonPath("$.meta.totalElements").value(4));
    }

    @Test
    void 띄어쓰기와_기호와_로마_숫자가_달라도_찾는다() throws Exception {
        insertPolicy("산모·신생아 건강관리 지원");
        insertPolicy("K-패스");
        insertPolicy("국가장학금 II유형(대학연계지원형)");
        insertPolicy("국가장학금 Ⅰ유형 (학생직접지원형)");
        insertPolicy("희망사다리 장학사업(Ⅰ, Ⅱ유형)");

        assertThat(names("산모신생아건강관리")).containsExactly("산모·신생아 건강관리 지원");
        assertThat(names("k패스")).containsExactly("K-패스");
        assertThat(names("국가장학금 1유형")).containsExactly("국가장학금 Ⅰ유형 (학생직접지원형)");
        assertThat(names("국가장학금2유형")).containsExactly("국가장학금 II유형(대학연계지원형)");
        assertThat(names("희망사다리 1유형")).containsExactly("희망사다리 장학사업(Ⅰ, Ⅱ유형)");
    }

    @Test
    void 기관_이름을_함께_적어_같은_이름의_정책을_고를_수_있다() throws Exception {
        insertPolicy("청년내일저축계좌", "대구광역시 보건복지국", null, null);
        insertPolicy("청년내일저축계좌", "경상남도", null, null);
        insertPolicy("청년 전세 지원", "대구광역시", null, null);

        assertThat(ids("대구 청년내일저축계좌")).hasSize(1);
        assertThat(ids("청년내일저축계좌")).hasSize(2);
        assertThat(names("대구")).isEmpty(); // 기관 이름만으로는 찾지 않는다
    }

    @Test
    void 이름이_같은_만큼_가까우면_전국_정책이_먼저다() throws Exception {
        insertPolicy("청년월세 지원사업");
        long local = insertPolicy("청년월세 지원");
        jdbcClient.sql("UPDATE policies SET region_code = '43' WHERE id = ?").param(local).update();

        assertThat(names("청년월세")).containsExactly("청년월세 지원사업", "청년월세 지원");
    }

    @Test
    void 흔히_부르는_이름으로도_정식_이름을_찾는다() throws Exception {
        insertPolicy("자영업자 실업급여");
        insertPolicy("구직급여");

        assertThat(names("실업급여")).containsExactly("구직급여", "자영업자 실업급여");
        assertThat(names("실업 급여")).containsExactly("구직급여", "자영업자 실업급여");
    }

    @Test
    void 흔히_부르는_이름에_다른_말을_붙여도_정식_이름을_찾는다() throws Exception {
        // 기관 이름 "한국장학재단"에도 "국장"이 들어 있다
        insertPolicy("중소기업 취업연계 장학금(희망사다리 Ⅰ유형)", "(재)한국장학재단", null, null);
        insertPolicy("국가장학금 I유형(학생직접지원형)", "(재)한국장학재단", null, null);
        insertPolicy("구직급여 지원", "대구광역시", null, null);

        assertThat(names("국장 1유형")).containsExactly("국가장학금 I유형(학생직접지원형)");
        assertThat(names("국장1유형")).containsExactly("국가장학금 I유형(학생직접지원형)");
        assertThat(names("대구 실업급여")).containsExactly("구직급여 지원");
    }

    @Test
    void 시도_이름을_줄여_적어도_그_지역_정책을_찾는다() throws Exception {
        insertPolicy("구미형 청년월세 지원", "경상북도 구미시", null, null);
        long center = insertPolicy("청년월세 지원", "구미시청년센터", null, null);
        jdbcClient.sql("UPDATE policies SET region_code = '47190' WHERE id = ?").param(center).update();
        insertPolicy("청년월세 지원사업", "경상남도", null, null);
        insertPolicy("청년월세 특별지원");
        insertPolicy("부산 청년 통장", "경상북도", null, null);

        assertThat(names("경북 청년월세")).containsExactlyInAnyOrder("구미형 청년월세 지원", "청년월세 지원");
        assertThat(names("경상북도 청년월세")).containsExactlyInAnyOrder("구미형 청년월세 지원", "청년월세 지원");
        assertThat(names("부산시 청년월세")).isEmpty();
        assertThat(names("경북")).isEmpty(); // 지역만으로는 찾지 않는다
    }

    @Test
    void 붙여_넣은_공백으로_띄어_써도_찾는다() throws Exception {
        insertPolicy("청년내일저축계좌", "대구광역시", null, null);

        assertThat(names("대구\u00a0청년내일저축계좌")).hasSize(1);
        assertThat(names("대구\u3000청년내일저축계좌")).hasSize(1);
    }

    @Test
    void 띄어_쓴_말이_아주_많으면_앞의_몇_개만_본다() throws Exception {
        insertPolicy("청년 월세 지원");

        assertThat(PolicyNameKeyword.of("월세 ".repeat(4000)).orElseThrow().words()).hasSize(1);
        assertThat(PolicyNameKeyword.of(IntStream.range(0, 4000).mapToObj(i -> "말" + i).collect(Collectors.joining(" "))).orElseThrow().words())
                .hasSize(10);
        assertThat(names("월세 ".repeat(200))).containsExactly("청년 월세 지원");
    }

    @Test
    void 묶여서_숨은_정책의_이름으로도_대표_정책을_찾는다() throws Exception {
        long shown = insertPolicy("통합문화이용권");
        long hidden = insertPolicy("문화누리카드 발급");
        jdbcClient.sql("UPDATE policies SET duplicate_of = ? WHERE id = ?").params(shown, hidden).update();

        assertThat(names("문화누리카드")).containsExactly("통합문화이용권");
    }

    @Test
    void 찾는_말에_글자가_없으면_결과가_없고_찾는_말이_비면_모두_준다() throws Exception {
        insertPolicy("구직급여");

        assertThat(names("%")).isEmpty();
        assertThat(names("・ ")).isEmpty();
        assertThat(names(" ")).containsExactly("구직급여");
    }

    private List<String> names(String keyword) throws Exception {
        return read(keyword, "$.data[*].name");
    }

    private List<Integer> ids(String keyword) throws Exception {
        return read(keyword, "$.data[*].policyId");
    }

    private <T> List<T> read(String keyword, String path) throws Exception {
        return JsonPath.read(mockMvc.perform(get("/api/v1/policies").param("keyword", keyword).param("nameOnly", "true"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), path);
    }
}
