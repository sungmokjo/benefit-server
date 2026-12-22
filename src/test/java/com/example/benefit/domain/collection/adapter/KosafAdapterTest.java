package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceStub.get;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import com.example.benefit.domain.policy.service.SourceHash;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ResponseCreator;

class KosafAdapterTest {

    private static final URI DOCS = URI.create("https://infuser.odcloud.kr/oas/docs?namespace=15028252/v1");
    private static final String DOCS_JSON = """
            {"openapi":"3.0.1","paths":{
             "/15028252/v1/uddi:aaa":{"get":{"summary":"한국장학재단_학자금지원정보(대학생)_20260930"}},
             "/15028252/v1/uddi:bbb":{"get":{"summary":"한국장학재단_학자금지원정보(대학생)_20261110"}},
             "/15028252/v1/uddi:ccc":{"get":{"summary":"한국장학재단_학자금지원정보(대학생)_20261031"}}}}""";
    private static final String SCHOLARSHIP = """
            {"번호":1,"운영기관명":"OO장학재단","상품명":"희망 장학금","운영기관구분":"민간","상품구분":"장학금","학자금유형구분":"성적우수",
             "대학구분":"4년제(5~6년제포함)","학년구분":"대학1학년","학과구분":"제한없음","성적기준 상세내용":"직전 학기 3.0 이상",
             "소득기준 상세내용":"","지원내역 상세내용":"200만 원","선발방법 상세내용":"서류 심사","선발인원 상세내용":"10명",
             "제출서류 상세내용":"성적증명서","홈페이지 주소":"www.example.or.kr","모집시작일":"2026-03-02","모집종료일":"2026-03-20"}""";

    private SourceStub stub;
    private KosafAdapter adapter;

    @BeforeEach
    void setUp() {
        stub = new SourceStub();
        adapter = new KosafAdapter(SourceStub.settings("https://api.odcloud.kr/api", 1000, 100), DOCS, stub.http,
                SourceStub.JSON, SourceStub.CLOCK);
    }

    @Test
    void 문서에서_가장_늦은_파일을_골라_받고_같은_기관_상품이_또_나오면_번호를_붙인다() {
        expectFile(SCHOLARSHIP, SCHOLARSHIP.replace("\"번호\":1", "\"번호\":2").replace("대학1학년", "대학2학년"),
                "{\"번호\":3,\"운영기관명\":\"OO시\",\"상품명\":\"학자금 대출 이자 지원\",\"상품구분\":\"대출\",\"학자금유형구분\":\"지역연고\"}");

        List<RawPolicy> fetched = adapter.fetch(RunMode.INCREMENTAL, null);

        stub.server.verify();
        String first = SourceHash.of("OO장학재단|희망 장학금|장학금|성적우수");
        assertThat(fetched).extracting(RawPolicy::sourceId)
                .containsExactly(first, first + "#2", SourceHash.of("OO시|학자금 대출 이자 지원|대출|지역연고"));
        assertThat(fetched.getFirst().payload()).doesNotContain("번호");
    }

    @Test
    void 정규화는_장학금과_대출을_가르고_모집_기간과_파일_기준일을_채운다() {
        expectFile(SCHOLARSHIP, "{\"번호\":2,\"운영기관명\":\"OO시\",\"상품명\":\"학자금 대출 이자 지원\",\"상품구분\":\"대출\"}");
        List<RawPolicy> fetched = adapter.fetch(RunMode.FULL, null);

        PolicyDraft draft = adapter.normalize(fetched.getFirst()).orElseThrow();

        assertThat(draft.name()).isEqualTo("희망 장학금");
        assertThat(draft.organization()).isEqualTo("OO장학재단");
        assertThat(draft.regions()).isNotNull().isEmpty();
        assertThat(draft.policyType()).isEqualTo(PolicyType.SCHOLARSHIP);
        assertThat(draft.sourceCategory()).isEqualTo("장학금 > 성적우수");
        assertThat(draft.applyStartAt()).isEqualTo(LocalDateTime.of(2026, 3, 2, 0, 0));
        assertThat(draft.applyEndAt()).isEqualTo(LocalDateTime.of(2026, 3, 20, 23, 59, 59));
        assertThat(draft.applyUrl()).isEqualTo("https://www.example.or.kr");
        assertThat(draft.targetText()).isEqualTo("대학: 4년제(5~6년제포함)\n학년: 대학1학년\n학과: 제한없음\n\n[성적 기준]\n직전 학기 3.0 이상");
        assertThat(draft.selectionCriteria()).isEqualTo("서류 심사\n\n[선발 인원]\n10명");
        assertThat(draft.supportContent()).isEqualTo("200만 원");
        assertThat(draft.documentsText()).isEqualTo("성적증명서");
        assertThat(draft.sourceModifiedAt()).isEqualTo(LocalDateTime.of(2026, 11, 10, 0, 0));
        assertThat(adapter.normalize(fetched.get(1)).orElseThrow().policyType()).isEqualTo(PolicyType.LOAN);
    }

    @Test
    void 대상_지역은_운영기관이_지자체면_그_지역이고_거주_조건이_없으면_전국이다() {
        assertThat(KosafAdapter.regions("지자체", "경기도 양평군", "양평군에 1년 이상 거주"))
                .containsExactly(new PolicyRegions.Region("41", "경기도 양평군"));
        assertThat(KosafAdapter.regions("대학교", "OO대학교", "해당 없음")).isNotNull().isEmpty();
        assertThat(KosafAdapter.regions("민간", "OO장학재단", null)).isNotNull().isEmpty();
        // 거주 조건이 있는데 어느 지역인지 모르거나, 지자체인데 기관명에 시도가 없으면 모른다
        assertThat(KosafAdapter.regions("민간", "OO장학회", "부모가 OO군에 거주")).isNull();
        assertThat(KosafAdapter.regions("지자체", "양평군", null)).isNull();
    }

    @Test
    void 문서에_자료_파일이_없으면_응답_형식이_바뀐_것이다() {
        stub.server.expect(get("/oas/docs")).andRespond(json("{\"paths\":{}}"));

        assertThatThrownBy(adapter::healthCheck)
                .isInstanceOf(SourceFormatException.class)
                .hasMessageContaining("자료 파일을 찾지 못했어요");
    }

    private void expectFile(String... rows) {
        stub.server.expect(get("/oas/docs", "namespace=15028252/v1")).andRespond(json(DOCS_JSON));
        stub.server.expect(get("/api/15028252/v1/uddi:bbb", "page=1", "perPage=1000"))
                .andExpect(header("Authorization", "Infuser " + SourceStub.KEY))
                .andRespond(json("{\"page\":1,\"perPage\":1000,\"totalCount\":" + rows.length + ",\"currentCount\":"
                        + rows.length + ",\"matchCount\":" + rows.length + ",\"data\":[" + String.join(",", rows) + "]}"));
    }

    private static ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }
}
