package com.example.benefit.domain.collection.adapter;

import static com.example.benefit.domain.collection.adapter.SourceStub.get;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.benefit.domain.collection.adapter.SourceTexts.ApplyPeriod;
import com.example.benefit.domain.collection.entity.RunMode;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.domain.collection.service.RawPolicy;
import com.example.benefit.domain.collection.service.SourceFormatException;
import com.example.benefit.domain.collection.service.SourceKeyException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class YouthCenterAdapterTest {

    private static final String BASE = "https://www.youthcenter.go.kr/go/ythip";
    private static final String PATH = "/go/ythip/getPlcy";
    private static final String POLICY = """
            {"plcyNo":"20261201005400110001","plcyNm":"청년 월세 한시 특별지원","inqCnt":999,"lclsfNm":"주거","mclsfNm":"주거비 지원",
             "sprvsnInstCdNm":"국토교통부","plcySprtCn":"월 최대 20만 원, 최대 24개월","plcyAplyMthdCn":"복지로 온라인 신청",
             "aplyUrlAddr":"https://www.bokjiro.go.kr","refUrlAddr1":"","refUrlAddr2":"www.molit.go.kr","sbmsnDcmntCn":"임대차계약서",
             "srngMthdCn":"소득·재산 조사","aplyPrdSeCd":"0057001","aplyYmd":"20261201 ~ 20261231","sprtTrgtAgeLmtYn":"N",
             "sprtTrgtMinAge":"19","sprtTrgtMaxAge":"34","addAplyQlfcCndCn":"무주택 청년","ptcpPrpTrgtCn":"주거급여 수급자",
             "bizPrdBgngYmd":"20260101","bizPrdEndYmd":"20261231","lastMdfcnDt":"2026-12-10 14:20:00"}""";

    private SourceStub stub;
    private YouthCenterAdapter adapter;

    @BeforeEach
    void setUp() {
        stub = new SourceStub();
        adapter = new YouthCenterAdapter(SourceStub.settings(BASE, 2, 1000), stub.http, SourceStub.JSON, SourceStub.CLOCK);
    }

    @Test
    void 목록을_끝까지_받고_조회수는_뺀다() {
        stub.server.expect(get(PATH, "apiKeyNm=" + SourceStub.KEY, "pageNum=1", "pageSize=2", "rtnType=json"))
                .andRespond(json(page(3, POLICY, "{\"plcyNo\":\"P2\",\"plcyNm\":\"둘째\",\"inqCnt\":1}")));
        stub.server.expect(get(PATH, "pageNum=2")).andRespond(json(page(3, "{\"plcyNo\":\"P3\",\"plcyNm\":\"셋째\"}")));

        List<RawPolicy> fetched = adapter.fetch(RunMode.INCREMENTAL, LocalDate.of(2026, 12, 16));

        stub.server.verify();
        assertThat(fetched).extracting(RawPolicy::sourceId).containsExactly("20261201005400110001", "P2", "P3");
        assertThat(fetched).allSatisfy(raw -> assertThat(raw.payload()).doesNotContain("inqCnt"));
    }

    @Test
    void 인증키_오류는_인증키_거부다() {
        stub.server.expect(get(PATH)).andRespond(json("{\"resultCode\":401,\"resultMessage\":\"인증키 오류\"}"));

        assertThatThrownBy(adapter::healthCheck)
                .isInstanceOf(SourceKeyException.class)
                .hasMessageContaining("resultCode=401");
    }

    @Test
    void result가_없는_응답은_오류다() {
        stub.server.expect(get(PATH)).andRespond(json("{\"resultCode\":500,\"resultMessage\":\"시스템 오류\"}"));

        assertThatThrownBy(adapter::healthCheck)
                .isInstanceOf(SourceApiException.class)
                .hasMessageContaining("resultCode=500");
    }

    @Test
    void 목록에_plcyNo가_하나도_없으면_응답_형식이_바뀐_것이다() {
        stub.server.expect(get(PATH, "pageNum=1")).andRespond(json(page(1, "{\"policyNo\":\"P1\",\"plcyNm\":\"첫째\"}")));

        assertThatThrownBy(() -> adapter.fetch(RunMode.FULL, null))
                .isInstanceOf(SourceFormatException.class)
                .hasMessageContaining("plcyNo가 하나도 없어요");
    }

    @Test
    void 정규화는_연령_조건과_신청_기간_사업_기간_원천_수정_시각을_채운다() {
        stub.server.expect(get(PATH)).andRespond(json(page(1, POLICY)));
        RawPolicy raw = adapter.fetch(RunMode.FULL, null).getFirst();

        PolicyDraft draft = adapter.normalize(raw).orElseThrow();

        assertThat(draft.name()).isEqualTo("청년 월세 한시 특별지원");
        assertThat(draft.organization()).isEqualTo("국토교통부");
        // 거주지역 코드가 없고 주관기관이 지자체가 아니면 전국(null)
        assertThat(draft.regionCode()).isNull();
        assertThat(draft.policyType()).isNull();
        assertThat(draft.sourceCategory()).isEqualTo("주거 > 주거비 지원");
        assertThat(draft.applyStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
        assertThat(draft.applyEndAt()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        assertThat(draft.applyPeriodText()).isNull();
        assertThat(draft.applyMethodText()).isEqualTo("복지로 온라인 신청");
        assertThat(draft.applyUrl()).isEqualTo("https://www.bokjiro.go.kr");
        assertThat(draft.sourceUrl()).isEqualTo("https://www.molit.go.kr");
        assertThat(draft.targetText()).isEqualTo("연령: 만 19세 ~ 34세\n\n무주택 청년\n\n[참여 제한 대상]\n주거급여 수급자");
        assertThat(draft.selectionCriteria()).isEqualTo("소득·재산 조사");
        assertThat(draft.supportContent()).isEqualTo("월 최대 20만 원, 최대 24개월");
        assertThat(draft.supportPeriodText()).isEqualTo("사업 기간 2026.01.01 ~ 2026.12.31");
        assertThat(draft.documentsText()).isEqualTo("임대차계약서");
        assertThat(draft.sourceModifiedAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 14, 20));
    }

    /** sprtTrgtAgeLmtYn은 온통청년 상세 화면과 같이 읽는다: Y가 '제한없음'이고, 그 밖에는 sprtTrgtMinAge~sprtTrgtMaxAge가 대상 나이다. */
    @Test
    void 나이_제한없음이면_나이가_적혀_있어도_나이_조건을_쓰지_않는다() {
        assertThat(ageText("Y", "19", "39")).isNull();
        assertThat(ageText("Y", "0", "0")).isNull();
        assertThat(ageText("Y", "", "")).isNull();
    }

    @Test
    void 나이_제한이_있으면_최소_최대_나이를_쓴다() {
        assertThat(ageText("N", "19", "39")).isEqualTo("연령: 만 19세 ~ 39세");
        assertThat(ageText("", "19", "39")).isEqualTo("연령: 만 19세 ~ 39세");
    }

    @Test
    void 나이가_한쪽만_있으면_이상이나_이하로_쓰고_0세나_빈_값은_없는_것으로_본다() {
        assertThat(ageText("N", "0", "34")).isEqualTo("연령: 만 34세 이하");
        assertThat(ageText("N", "", "34")).isEqualTo("연령: 만 34세 이하");
        assertThat(ageText("N", "19", "0")).isEqualTo("연령: 만 19세 이상");
        assertThat(ageText("N", "19", "")).isEqualTo("연령: 만 19세 이상");
        assertThat(ageText("N", "0", "0")).isNull();
        assertThat(ageText("N", "", "")).isNull();
    }

    /** 나이 말고는 대상 글이 없는 정책의 대상 글 */
    private String ageText(String unlimited, String min, String max) {
        String payload = "{\"plcyNo\":\"P1\",\"plcyNm\":\"청년 정책\",\"sprtTrgtAgeLmtYn\":\"" + unlimited
                + "\",\"sprtTrgtMinAge\":\"" + min + "\",\"sprtTrgtMaxAge\":\"" + max + "\"}";
        return adapter.normalize(new RawPolicy("P1", payload)).orElseThrow().targetText();
    }

    @Test
    void 대상_지역은_거주지역_코드로_정하고_코드가_없으면_주관기관이_지자체일_때_그_지자체다() {
        assertThat(regionCode(POLICY.replace("\"inqCnt\":999,", "\"zipCd\":\"11440\","))).isEqualTo("11440");
        assertThat(regionCode(POLICY.replace("\"inqCnt\":999,", "\"zipCd\":\"11440,11680\","))).isEqualTo("11");
        assertThat(regionCode(POLICY.replace("\"inqCnt\":999,", "\"zipCd\":\"11440,26110\","))).isNull();
        assertThat(regionCode(POLICY.replace("국토교통부", "서울특별시 마포구"))).isEqualTo("11440");
    }

    private String regionCode(String payload) {
        return adapter.normalize(new RawPolicy("P1", payload)).orElseThrow().regionCode();
    }

    @Test
    void 회차가_여럿이면_오늘_이후에_끝나는_첫_회차를_쓰고_원문을_남긴다() {
        ApplyPeriod period = YouthCenterAdapter.period("0057001", "20260302 ~ 20260331\\N20261201 ~ 20261231",
                LocalDate.of(2026, 12, 17));

        assertThat(period.start()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
        assertThat(period.end()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
        assertThat(period.text()).isEqualTo("20260302 ~ 20260331\n20261201 ~ 20261231");
    }

    @Test
    void 상시_코드는_상시_신청이고_마감_코드에_날짜가_없으면_마감이라고_남긴다() {
        assertThat(YouthCenterAdapter.period("0057002", "", LocalDate.of(2026, 12, 17))).isEqualTo(ApplyPeriod.ALWAYS);
        assertThat(YouthCenterAdapter.period("0057003", null, LocalDate.of(2026, 12, 17)).text()).isEqualTo("마감");
    }

    private static String page(int total, String... policies) {
        return "{\"resultCode\":200,\"resultMessage\":\"정상\",\"result\":{\"pagging\":{\"totCount\":" + total
                + ",\"pageNum\":1,\"pageSize\":2},\"youthPolicyList\":[" + String.join(",", policies) + "]}}";
    }

    private static org.springframework.test.web.client.ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }
}
