package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceStub.get;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import com.example.benefit.domain.collection.service.SourceKeyException;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ResponseCreator;

class BokjiroAdapterTest {

    private static final String CENTRAL_BASE = "https://apis.data.go.kr/B554287/NationalWelfareInformationsV001";
    private static final String CENTRAL_LIST = "/B554287/NationalWelfareInformationsV001/NationalWelfarelistV001";
    private static final String CENTRAL_DETAIL = "/B554287/NationalWelfareInformationsV001/NationalWelfaredetailedV001";
    private static final String LOCAL_BASE = "https://apis.data.go.kr/B554287/LocalGovernmentWelfareInformations";
    private static final String LOCAL_LIST = "/B554287/LocalGovernmentWelfareInformations/LcgvWelfarelist";
    private static final String LOCAL_DETAIL = "/B554287/LocalGovernmentWelfareInformations/LcgvWelfaredetailed";
    private static final String ENCODED_KEY = "abc%2Bdef%2Fghi%3D%3D";

    private static final String CENTRAL_LIST_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <wantedList><totalCount>3</totalCount><pageNo>1</pageNo><numOfRows>500</numOfRows>
            <resultCode>0</resultCode><resultMessage>SUCCESS</resultMessage>
            <servList><inqNum>100</inqNum><intrsThemaArray>주거,생활지원</intrsThemaArray><jurMnofNm>보건복지부</jurMnofNm>
            <onapPsbltYn>Y</onapPsbltYn><rprsCtadr>129</rprsCtadr><servDgst>주거급여 요약</servDgst>
            <servDtlLink>https://www.bokjiro.go.kr/ssis-tbu/twataa/wlfareInfo/moveTWAT52011M.do?wlfareInfoId=WLF00001</servDtlLink>
            <servId>WLF00001</servId><servNm>주거급여</servNm><sprtCycNm>월</sprtCycNm><srvPvsnNm>현금지급</srvPvsnNm></servList>
            <servList><inqNum>7</inqNum><servId>WLF00002</servId><servNm>둘째</servNm></servList>
            <servList><inqNum>8</inqNum><servId>WLF00003</servId><servNm>셋째</servNm></servList>
            </wantedList>""";
    private static final String CENTRAL_DETAIL_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <wantedDtl><resultCode>0</resultCode><resultMessage>SUCCESS</resultMessage>
            <servId>WLF00001</servId><servNm>주거급여</servNm><jurMnofNm>보건복지부</jurMnofNm>
            <tgtrDtlCn>소득인정액이 기준 중위소득 48% 이하</tgtrDtlCn><slctCritCn>소득·재산 조사</slctCritCn><alwServCn>임차료 지원</alwServCn>
            <applmetList><servSeCode>030</servSeCode><servSeDetailLink>-</servSeDetailLink><servSeDetailNm>읍면동 주민센터 방문 신청</servSeDetailNm></applmetList>
            <applmetList><servSeCode>030</servSeCode><servSeDetailLink>https://www.bokjiro.go.kr</servSeDetailLink><servSeDetailNm>복지로 온라인 신청</servSeDetailNm></applmetList>
            <inqplCtadrList><servSeCode>010</servSeCode><servSeDetailLink>129</servSeDetailLink><servSeDetailNm>보건복지상담센터</servSeDetailNm></inqplCtadrList>
            <baslawList><servSeCode>020</servSeCode><servSeDetailNm>국민기초생활 보장법</servSeDetailNm></baslawList>
            <basfrmList><servSeCode>040</servSeCode><servSeDetailLink>https://www.bokjiro.go.kr/form.hwp</servSeDetailLink><servSeDetailNm>사회보장급여 신청서</servSeDetailNm></basfrmList>
            </wantedDtl>""";

    private SourceStub stub;

    @BeforeEach
    void setUp() {
        stub = new SourceStub();
    }

    @Test
    void 중앙부처는_목록을_받고_상세는_한도_안에서_못_쌓은_것부터_받아_조회수를_빼고_묶는다() {
        BokjiroCentralAdapter adapter = central(100, Map.of("WLF00002", LocalDate.of(2026, 12, 10)));
        stub.server.expect(get(CENTRAL_LIST, "callTp=L", "srchKeyCode=003", "pageNo=1", "numOfRows=500"))
                .andRespond(xml(CENTRAL_LIST_XML));
        stub.server.expect(get(CENTRAL_DETAIL, "callTp=D", "servId=WLF00001")).andRespond(xml(CENTRAL_DETAIL_XML));
        stub.server.expect(get(CENTRAL_DETAIL, "servId=WLF00003")).andRespond(xml(detail("WLF00003", "셋째")));
        stub.server.expect(get(CENTRAL_DETAIL, "servId=WLF00002")).andRespond(xml(detail("WLF00002", "둘째")));

        List<RawPolicy> fetched = adapter.fetch(RunMode.INCREMENTAL, LocalDate.of(2026, 12, 16));

        stub.server.verify();
        assertThat(fetched).extracting(RawPolicy::sourceId).containsExactly("WLF00001", "WLF00003", "WLF00002");
        assertThat(fetched.getFirst().payload()).contains("\"servNm\":\"주거급여\"", "\"tgtrDtlCn\"")
                .doesNotContain("inqNum", "resultCode");
    }

    @Test
    void 인증키는_주소에_한_번만_인코딩해_싣는다() {
        BokjiroCentralAdapter adapter = central(100, Map.of());
        stub.server.expect(request -> assertThat(request.getURI().getRawQuery()).contains("serviceKey=" + ENCODED_KEY))
                .andRespond(xml(CENTRAL_LIST_XML.replace("<totalCount>3", "<totalCount>0")));

        adapter.healthCheck();

        stub.server.verify();
    }

    @Test
    void 하루_한도에_닿으면_목록과_상태_확인_몫을_남기고_나머지는_다음_수집으로_넘긴다() {
        // 한도 6 = 목록 1 + 상세 1 + 남겨 둘 몫(목록 1 + 상태 확인 3)
        BokjiroCentralAdapter adapter = central(6, Map.of());
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml(CENTRAL_LIST_XML));
        stub.server.expect(get(CENTRAL_DETAIL, "servId=WLF00001")).andRespond(xml(CENTRAL_DETAIL_XML));

        List<RawPolicy> fetched = adapter.fetch(RunMode.FULL, null);

        stub.server.verify();
        assertThat(fetched).extracting(RawPolicy::sourceId).containsExactly("WLF00001");
    }

    @Test
    void 상세_조회_중_포털이_한도_초과로_응답하면_거기서_멈추고_실패로_보지_않는다() {
        BokjiroCentralAdapter adapter = central(100, Map.of());
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml(CENTRAL_LIST_XML));
        stub.server.expect(get(CENTRAL_DETAIL, "servId=WLF00001")).andRespond(xml(CENTRAL_DETAIL_XML));
        stub.server.expect(get(CENTRAL_DETAIL, "servId=WLF00002")).andRespond(xml(gatewayError("22",
                "LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR")));

        List<RawPolicy> fetched = adapter.fetch(RunMode.FULL, null);

        stub.server.verify();
        assertThat(fetched).extracting(RawPolicy::sourceId).containsExactly("WLF00001");
    }

    @Test
    void 인증키가_등록되지_않았거나_만료됐다는_포털_오류는_인증키_거부다() {
        BokjiroCentralAdapter adapter = central(100, Map.of());
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml(gatewayError("30", "SERVICE_KEY_IS_NOT_REGISTERED_ERROR")));
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml(gatewayError("31", "DEADLINE_HAS_EXPIRED_ERROR")));

        assertThatThrownBy(() -> adapter.fetch(RunMode.FULL, null))
                .isInstanceOf(SourceKeyException.class)
                .hasMessageContaining("공공데이터포털 오류 30 SERVICE_KEY_IS_NOT_REGISTERED_ERROR");
        assertThatThrownBy(adapter::healthCheck)
                .isInstanceOf(SourceKeyException.class)
                .hasMessageContaining("31 DEADLINE_HAS_EXPIRED_ERROR");
    }

    @Test
    void 목록에서_다른_포털_오류가_나면_수집_실패다() {
        BokjiroCentralAdapter adapter = central(100, Map.of());
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml(gatewayError("12", "NO_OPENAPI_SERVICE_ERROR")));

        assertThatThrownBy(() -> adapter.fetch(RunMode.FULL, null))
                .isInstanceOf(SourceApiException.class)
                .hasMessageContaining("공공데이터포털 오류 12 NO_OPENAPI_SERVICE_ERROR");
    }

    @Test
    void 전체_건수가_있는데_목록이_비었거나_servId가_없으면_응답_형식이_바뀐_것이다() {
        BokjiroCentralAdapter adapter = central(100, Map.of());
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml("<wantedList><totalCount>3</totalCount><resultCode>0</resultCode>"
                + "<serviceList><servId>WLF00001</servId></serviceList></wantedList>"));
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml("<wantedList><totalCount>1</totalCount><resultCode>0</resultCode>"
                + "<servList><serviceId>WLF00001</serviceId><servNm>주거급여</servNm></servList></wantedList>"));

        assertThatThrownBy(() -> adapter.fetch(RunMode.FULL, null))
                .isInstanceOf(SourceFormatException.class)
                .hasMessageContaining("servList가 비었어요");
        assertThatThrownBy(() -> adapter.fetch(RunMode.FULL, null))
                .isInstanceOf(SourceFormatException.class)
                .hasMessageContaining("servId가 하나도 없어요");
    }

    @Test
    void 연결_오류_메시지에_인증키가_남지_않는다() {
        BokjiroCentralAdapter adapter = central(100, Map.of());
        stub.server.expect(get(CENTRAL_LIST)).andRespond(withException(new IOException("Connection reset " + ENCODED_KEY)));

        assertThatThrownBy(adapter::healthCheck)
                .isInstanceOf(SourceApiException.class)
                .hasMessageContaining("Connection reset ****")
                .hasMessageNotContaining(ENCODED_KEY)
                .hasMessageNotContaining(SourceStub.KEY);
    }

    @Test
    void 상세를_하나도_받지_못하면_수집_실패다() {
        BokjiroCentralAdapter adapter = central(100, Map.of());
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml(CENTRAL_LIST_XML));
        for (int i = 0; i < 3; i++) {
            stub.server.expect(get(CENTRAL_DETAIL)).andRespond(xml("<wantedDtl><resultCode>10</resultCode>"
                    + "<resultMessage>NO DATA</resultMessage></wantedDtl>"));
        }

        assertThatThrownBy(() -> adapter.fetch(RunMode.FULL, null))
                .isInstanceOf(SourceApiException.class)
                .hasMessageContaining("하나도 받지 못했어요");
    }

    @Test
    void 중앙부처_정규화는_신청_방법_문의처_근거_법령_서식을_목록에서_모은다() {
        BokjiroCentralAdapter adapter = central(100, Map.of());
        stub.server.expect(get(CENTRAL_LIST)).andRespond(xml(CENTRAL_LIST_XML.replace("<totalCount>3", "<totalCount>1")
                .replaceAll("<servList><inqNum>[78]</inqNum>.*?</servList>", "")));
        stub.server.expect(get(CENTRAL_DETAIL)).andRespond(xml(CENTRAL_DETAIL_XML));
        RawPolicy raw = adapter.fetch(RunMode.FULL, null).getFirst();

        PolicyDraft draft = adapter.normalize(raw).orElseThrow();

        assertThat(draft.name()).isEqualTo("주거급여");
        assertThat(draft.organization()).isEqualTo("보건복지부");
        assertThat(draft.regions()).isNotNull().isEmpty();
        assertThat(draft.policyType()).isEqualTo(PolicyType.CASH);
        assertThat(draft.sourceCategory()).isEqualTo("주거,생활지원");
        assertThat(draft.applyMethodText()).isEqualTo("읍면동 주민센터 방문 신청\n복지로 온라인 신청 https://www.bokjiro.go.kr");
        assertThat(draft.applyUrl()).startsWith("https://www.bokjiro.go.kr/ssis-tbu/");
        assertThat(draft.sourceUrl()).isEqualTo(draft.applyUrl());
        assertThat(draft.targetText()).isEqualTo("소득인정액이 기준 중위소득 48% 이하");
        assertThat(draft.supportContent()).isEqualTo("임차료 지원");
        assertThat(draft.supportPeriodText()).isEqualTo("지원 주기: 월");
        assertThat(draft.contactText()).isEqualTo("129\n보건복지상담센터 129");
        assertThat(draft.lawBasis()).isEqualTo("국민기초생활 보장법");
        assertThat(draft.documentsText()).isEqualTo("사회보장급여 신청서");
        assertThat(draft.sourceModifiedAt()).isNull();
    }

    @Test
    void 지자체는_못_쌓은_것_다음으로_마지막_수집_뒤에_원천이_고친_것을_먼저_받는다() {
        BokjiroLocalAdapter adapter = local(Map.of("WLF00000002", LocalDate.of(2026, 12, 10),
                "WLF00000003", LocalDate.of(2026, 12, 10)));
        stub.server.expect(get(LOCAL_LIST, "pageNo=1", "numOfRows=500")).andRespond(xml("""
                <wantedList><totalCount>3</totalCount><resultCode>0</resultCode>
                <servList><servId>WLF00000003</servId><servNm>셋째</servNm><lastModYmd>20261201</lastModYmd></servList>
                <servList><servId>WLF00000002</servId><servNm>둘째</servNm><lastModYmd>20261215</lastModYmd></servList>
                <servList><servId>WLF00000001</servId><servNm>첫째</servNm><lastModYmd>20261201</lastModYmd></servList>
                </wantedList>"""));
        stub.server.expect(get(LOCAL_DETAIL, "servId=WLF00000001")).andRespond(xml(detail("WLF00000001", "첫째")));
        stub.server.expect(get(LOCAL_DETAIL, "servId=WLF00000002")).andRespond(xml(detail("WLF00000002", "둘째")));
        stub.server.expect(get(LOCAL_DETAIL, "servId=WLF00000003")).andRespond(xml(detail("WLF00000003", "셋째")));

        List<RawPolicy> fetched = adapter.fetch(RunMode.INCREMENTAL, LocalDate.of(2026, 12, 16));

        stub.server.verify();
        assertThat(fetched).extracting(RawPolicy::sourceId).containsExactly("WLF00000001", "WLF00000002", "WLF00000003");
    }

    @Test
    void 지자체_정규화는_시도_시군구를_기관으로_시행_기간과_수정일을_채운다() {
        BokjiroLocalAdapter adapter = local(Map.of());
        stub.server.expect(get(LOCAL_LIST)).andRespond(xml("""
                <wantedList><totalCount>1</totalCount><resultCode>0</resultCode>
                <servList><servId>WLF00000131</servId><servNm>강남구 청년 월세</servNm><inqNum>55</inqNum>
                <servDtlLink>https://www.bokjiro.go.kr/ssis-tbu/twataa/wlfareInfo/moveTWAT52015M.do?wlfareInfoId=WLF00000131</servDtlLink>
                <intrsThemaNmArray>주거</intrsThemaNmArray><lastModYmd>20261215</lastModYmd></servList>
                </wantedList>"""));
        stub.server.expect(get(LOCAL_DETAIL)).andRespond(xml("""
                <wantedDtl><resultCode>0</resultCode><resultMessage>SUCCESS</resultMessage>
                <servId>WLF00000131</servId><servNm>강남구 청년 월세</servNm><enfcBgngYmd>20160101</enfcBgngYmd>
                <enfcEndYmd>99991231</enfcEndYmd><bizChrDeptNm>청년정책과</bizChrDeptNm><ctpvNm>서울특별시</ctpvNm>
                <sggNm>강남구</sggNm><sprtCycNm>월</sprtCycNm><srvPvsnNm>현금지급</srvPvsnNm><aplyMtdNm>방문</aplyMtdNm>
                <sprtTrgtCn>관내 거주 청년</sprtTrgtCn><slctCritCn>소득 기준</slctCritCn><alwServCn>월 20만 원</alwServCn>
                <aplyMtdCn>주민센터 방문 신청</aplyMtdCn><inqNum>55</inqNum><lastModYmd>20261215</lastModYmd>
                <inqplCtadrList><wlfareInfoDtlCd>010</wlfareInfoDtlCd><wlfareInfoReldNm>청년정책과</wlfareInfoReldNm>
                <wlfareInfoReldCn>02-3423-0000</wlfareInfoReldCn></inqplCtadrList>
                <baslawList><wlfareInfoDtlCd>020</wlfareInfoDtlCd><wlfareInfoReldNm>강남구 청년 기본 조례</wlfareInfoReldNm>
                <wlfareInfoReldCn></wlfareInfoReldCn></baslawList>
                </wantedDtl>"""));
        RawPolicy raw = adapter.fetch(RunMode.FULL, null).getFirst();

        PolicyDraft draft = adapter.normalize(raw).orElseThrow();

        assertThat(raw.payload()).doesNotContain("inqNum");
        assertThat(draft.organization()).isEqualTo("서울특별시 강남구");
        assertThat(draft.regions()).containsExactly(new PolicyRegions.Region("11", "서울특별시 강남구"));
        assertThat(draft.policyType()).isEqualTo(PolicyType.CASH);
        assertThat(draft.sourceCategory()).isEqualTo("주거");
        assertThat(draft.applyMethodText()).isEqualTo("주민센터 방문 신청");
        assertThat(draft.targetText()).isEqualTo("관내 거주 청년");
        assertThat(draft.supportPeriodText()).isEqualTo("시행 2016.01.01 ~ / 지원 주기: 월");
        assertThat(draft.contactText()).isEqualTo("청년정책과 02-3423-0000");
        assertThat(draft.lawBasis()).isEqualTo("강남구 청년 기본 조례");
        assertThat(draft.sourceUrl()).endsWith("wlfareInfoId=WLF00000131");
        assertThat(draft.applyUrl()).isNull();
        assertThat(draft.sourceModifiedAt()).isEqualTo(LocalDateTime.of(2026, 12, 15, 0, 0));
    }

    private BokjiroCentralAdapter central(int dailyLimit, Map<String, LocalDate> lastCollected) {
        return new BokjiroCentralAdapter(SourceStub.settings(CENTRAL_BASE, 500, dailyLimit), stub.http, SourceStub.JSON,
                SourceStub.CLOCK, source -> lastCollected);
    }

    private BokjiroLocalAdapter local(Map<String, LocalDate> lastCollected) {
        return new BokjiroLocalAdapter(SourceStub.settings(LOCAL_BASE, 500, 1000), stub.http, SourceStub.JSON,
                SourceStub.CLOCK, source -> lastCollected);
    }

    private static String detail(String serviceId, String name) {
        return "<wantedDtl><resultCode>0</resultCode><resultMessage>SUCCESS</resultMessage><servId>" + serviceId
                + "</servId><servNm>" + name + "</servNm></wantedDtl>";
    }

    private static String gatewayError(String code, String authMessage) {
        return "<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg><returnAuthMsg>" + authMessage
                + "</returnAuthMsg><returnReasonCode>" + code + "</returnReasonCode></cmmMsgHeader></OpenAPI_ServiceResponse>";
    }

    private static ResponseCreator xml(String body) {
        return withSuccess(body, MediaType.APPLICATION_XML);
    }
}
