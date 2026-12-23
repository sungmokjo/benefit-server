package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceStub.get;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import com.example.benefit.domain.collection.service.SourceKeyException;
import com.example.benefit.domain.document.parser.DocumentTextParser;
import com.example.benefit.domain.document.parser.ParsedDocument;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

class Gov24AdapterTest {

    private static final String BASE = "https://api.odcloud.kr/api";
    private static final String LIST = "/api/gov24/v3/serviceList";
    private static final String DETAIL = "/api/gov24/v3/serviceDetail";
    private static final String CONDITIONS = "/api/gov24/v3/supportConditions";

    private static final String LIST_A = """
            {"서비스ID":"A100","서비스명":"청년 월세 지원","지원유형":"현금","소관기관명":"국토교통부","서비스분야":"주거·자립",
             "신청기한유형":"기간설정","신청기한":"2026.12.01 ~ 2026.12.31","접수기관":"주민센터","상세조회URL":"https://www.gov.kr/portal/rcvfvrSvc/dtlEx/A100",
             "지원대상":"목록 지원대상","부서명":"청년정책과","전화문의":"1599-0001","조회수":1234,"수정일시":"20261215093000"}""";
    private static final String DETAIL_A = """
            {"서비스ID":"A100","서비스명":"청년 월세 지원","지원유형":"현금","소관기관명":"국토교통부","신청기한유형":"기간설정",
             "신청기한":"2026.12.01 ~ 2026.12.31","지원대상":"만 19~34세 무주택 청년","선정기준":"중위소득 60% 이하","지원내용":"월 최대 20만 원",
             "신청방법":"복지로 또는 주민센터","구비서류":"임대차계약서","공무원확인구비서류":"주민등록표 등본","접수기관명":"관할 주민센터",
             "문의처":"마이홈 콜센터 1600-1004","온라인신청사이트URL":"https://www.bokjiro.go.kr","법령":"청년기본법","수정일시":"2026-12-15"}""";

    private SourceStub stub;
    private Gov24Adapter adapter;

    @BeforeEach
    void setUp() {
        stub = new SourceStub();
        adapter = new Gov24Adapter(SourceStub.settings(BASE, 2, 100), stub.http, SourceStub.JSON, SourceStub.CLOCK);
    }

    @Test
    void FULL은_세_API를_통째로_받아_서비스ID로_묶고_조회수는_뺀다() {
        stub.server.expect(get(DETAIL, "page=1", "perPage=2")).andExpect(header("Authorization", "Infuser " + SourceStub.KEY))
                .andRespond(json(page(1, List.of(DETAIL_A))));
        stub.server.expect(get(CONDITIONS, "page=1"))
                .andRespond(json(page(1, List.of("{\"서비스ID\":\"A100\",\"서비스명\":\"청년 월세 지원\",\"JA0101\":\"Y\",\"JA0102\":null,\"JA0110\":19,\"JA0111\":34}"))));
        stub.server.expect(get(LIST, "page=1", "perPage=2"))
                .andRespond(json(page(3, List.of(LIST_A, "{\"서비스ID\":\"B200\",\"서비스명\":\"둘째\"}"))));
        stub.server.expect(get(LIST, "page=2", "perPage=2"))
                .andRespond(json(page(3, List.of("{\"서비스ID\":\"C300\",\"서비스명\":\"셋째\"}"))));

        List<RawPolicy> fetched = adapter.fetch(RunMode.FULL, null);

        stub.server.verify();
        assertThat(fetched).extracting(RawPolicy::sourceId).containsExactly("A100", "B200", "C300");
        String payload = fetched.getFirst().payload();
        assertThat(payload).contains("\"구비서류\":\"임대차계약서\"", "\"JA0101\":\"Y\"", "\"JA0110\":19")
                .doesNotContain("조회수", "JA0102");
        assertThat(fetched.get(1).payload()).contains("\"detail\":null");
    }

    @Test
    void INCREMENTAL은_since_3일_전부터_수정된_목록만_받고_그_서비스의_상세와_지원조건을_받는다() {
        stub.server.expect(get(LIST, "cond[수정일시::GTE]=20261213000000"))
                .andRespond(json("{\"page\":1,\"perPage\":2,\"totalCount\":10941,\"matchCount\":1,\"currentCount\":1,\"data\":[" + LIST_A + "]}"));
        stub.server.expect(get(DETAIL, "cond[서비스ID::EQ]=A100")).andRespond(json(page(1, List.of(DETAIL_A))));
        stub.server.expect(get(CONDITIONS, "cond[서비스ID::EQ]=A100")).andRespond(json(page(0, List.of())));

        List<RawPolicy> fetched = adapter.fetch(RunMode.INCREMENTAL, LocalDate.of(2026, 12, 16));

        stub.server.verify();
        assertThat(fetched).extracting(RawPolicy::sourceId).containsExactly("A100");
        assertThat(fetched.getFirst().payload()).contains("\"conditions\":null", "\"신청방법\":\"복지로 또는 주민센터\"");
    }

    @Test
    void data_없는_응답은_오류다() {
        stub.server.expect(get(LIST)).andRespond(json("{\"code\":0,\"msg\":\"정상\"}"));

        assertThatThrownBy(adapter::healthCheck)
                .isInstanceOf(SourceApiException.class)
                .hasMessageContaining("data가 없어요");
    }

    @Test
    void 인증키_오류_응답은_인증키_거부이고_메시지에서_키를_가린다() {
        stub.server.expect(get(LIST)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"code\":-4,\"msg\":\"등록되지 않은 인증키 " + SourceStub.KEY + "\"}"));

        assertThatThrownBy(adapter::healthCheck)
                .isInstanceOf(SourceKeyException.class)
                .hasMessageContaining("HTTP 401")
                .hasMessageContaining("****")
                .hasMessageNotContaining(SourceStub.KEY);
    }

    @Test
    void 하루_호출_한도를_넘기면_멈춘다() {
        Gov24Adapter limited = new Gov24Adapter(SourceStub.settings(BASE, 2, 1), stub.http, SourceStub.JSON, SourceStub.CLOCK);
        stub.server.expect(get(LIST)).andRespond(json(page(1, List.of(LIST_A))));
        limited.healthCheck();

        assertThatThrownBy(limited::healthCheck).isInstanceOf(CallLimitExceededException.class);
    }

    @Test
    void 구비서류에_이어_붙인_공무원_확인_서류를_서류_목록을_나눌_때_알아본다() {
        PolicyDraft draft = adapter.normalize(fetchOne()).orElseThrow();

        assertThat(DocumentTextParser.parse(draft.documentsText())).extracting(ParsedDocument::name, ParsedDocument::govCheck)
                .containsExactly(tuple("임대차계약서 사본", false), tuple("주민등록등본", true));
    }

    @Test
    void 정규화는_상세를_먼저_쓰고_신청_기간_신청처_구비서류_원천_수정_시각을_채운다() {
        RawPolicy raw = fetchOne();

        PolicyDraft draft = adapter.normalize(raw).orElseThrow();

        assertThat(draft.name()).isEqualTo("청년 월세 지원");
        assertThat(draft.organization()).isEqualTo("국토교통부");
        assertThat(draft.regionCode()).isNull();
        assertThat(draft.policyType()).isEqualTo(PolicyType.CASH);
        assertThat(draft.sourceCategory()).isEqualTo("주거·자립");
        assertThat(draft.applyStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
        assertThat(draft.applyEndAt()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        assertThat(draft.applyPeriodText()).isNull();
        assertThat(draft.applyPlaceText()).isEqualTo("관할 주민센터");
        assertThat(draft.applyMethodText()).isEqualTo("복지로 또는 주민센터");
        assertThat(draft.applyUrl()).isEqualTo("https://www.bokjiro.go.kr");
        assertThat(draft.sourceUrl()).isEqualTo("https://www.gov.kr/portal/rcvfvrSvc/dtlEx/A100");
        assertThat(draft.targetText()).isEqualTo("만 19~34세 무주택 청년");
        assertThat(draft.selectionCriteria()).isEqualTo("중위소득 60% 이하");
        assertThat(draft.supportContent()).isEqualTo("월 최대 20만 원");
        assertThat(draft.contactText()).isEqualTo("마이홈 콜센터 1600-1004");
        assertThat(draft.lawBasis()).isEqualTo("청년기본법");
        assertThat(draft.documentsText()).isEqualTo("임대차계약서\n\n[담당 공무원이 확인하는 서류]\n주민등록표 등본");
        assertThat(draft.sourceModifiedAt()).isEqualTo(LocalDateTime.of(2026, 12, 15, 9, 30));
        assertThat(draft.supportConditions()).isEmpty();
    }

    @Test
    void 지원조건은_해당하는_JA_코드와_나이를_정부24_지원조건으로_넘긴다() {
        RawPolicy raw = new RawPolicy("A100", "{\"list\":{\"서비스ID\":\"A100\",\"서비스명\":\"청년 월세 지원\"},\"detail\":null,"
                + "\"conditions\":{\"JA0101\":\"Y\",\"JA0110\":19,\"JA0111\":34.0}}");

        assertThat(adapter.normalize(raw).orElseThrow().supportConditions())
                .containsExactly(entry("JA0101", "Y"), entry("JA0110", "19"), entry("JA0111", "34"));
    }

    @Test
    void 목록에_서비스ID가_하나도_없으면_응답_형식이_바뀐_것이다() {
        stub.server.expect(get(DETAIL, "page=1")).andRespond(json(page(0, List.of())));
        stub.server.expect(get(CONDITIONS, "page=1")).andRespond(json(page(0, List.of())));
        stub.server.expect(get(LIST, "page=1")).andRespond(json(page(1, List.of("{\"서비스아이디\":\"A100\",\"서비스명\":\"청년 월세 지원\"}"))));

        assertThatThrownBy(() -> adapter.fetch(RunMode.FULL, null))
                .isInstanceOf(SourceFormatException.class)
                .hasMessageContaining("서비스ID가 하나도 없어요");
    }

    @Test
    void 상시신청과_접수기관별_상이를_구분한다() {
        assertThat(Gov24Adapter.period("상시신청", "상시신청").alwaysOpen()).isTrue();
        assertThat(Gov24Adapter.period("접수기관별상이", null).text()).isEqualTo("접수기관별 상이");
        assertThat(Gov24Adapter.period("직접입력", "예산 소진 시까지").text()).isEqualTo("예산 소진 시까지");
    }

    @Test
    void 대상_지역은_소관기관이_지자체면_그_지자체이고_부처나_공공기관이면_전국이다() {
        assertThat(regionCode("서울특별시 마포구")).isEqualTo("11440");
        assertThat(regionCode("서울특별시교육청")).isEqualTo("11");
        assertThat(regionCode("국민건강보험공단")).isNull();
    }

    private String regionCode(String organization) {
        RawPolicy raw = new RawPolicy("A100", "{\"list\":{\"서비스ID\":\"A100\",\"서비스명\":\"청년 월세 지원\",\"소관기관명\":\""
                + organization + "\"},\"detail\":null}");
        return adapter.normalize(raw).orElseThrow().regionCode();
    }

    @Test
    void 서비스명이_없으면_정책으로_만들지_않는다() {
        assertThat(adapter.normalize(new RawPolicy("X", "{\"list\":{\"서비스ID\":\"X\"},\"detail\":null}"))).isEmpty();
    }

    private RawPolicy fetchOne() {
        stub.server.expect(get(LIST)).andRespond(json("{\"totalCount\":10941,\"matchCount\":1,\"data\":[" + LIST_A + "]}"));
        stub.server.expect(get(DETAIL)).andRespond(json(page(1, List.of(DETAIL_A))));
        stub.server.expect(get(CONDITIONS)).andRespond(json(page(0, List.of())));
        return adapter.fetch(RunMode.INCREMENTAL, LocalDate.of(2026, 12, 16)).getFirst();
    }

    private static String page(int totalCount, List<String> rows) {
        return "{\"page\":1,\"perPage\":2,\"totalCount\":" + totalCount + ",\"currentCount\":" + rows.size()
                + ",\"matchCount\":" + totalCount + ",\"data\":[" + String.join(",", rows) + "]}";
    }

    private static org.springframework.test.web.client.ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }
}
