package com.example.benefit.domain.document.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class MyDocumentApiTest extends ApiTestSupport {

    private long rentPolicyId;
    private long transitPolicyId;

    @BeforeEach
    void setUp() throws Exception {
        rentPolicyId = insertPolicy("청년 월세 지원 (예시)");
        transitPolicyId = insertPolicy("청년 교통비 환급 (예시)");
        replaceDocuments(rentPolicyId, """
                {"documents": [
                  {"documentId": 1, "requirement": "REQUIRED", "govCheck": false, "sourceText": "주민등록등본 1부"},
                  {"documentId": 11, "requirement": "REQUIRED", "govCheck": false, "sourceText": "임대차계약서 사본"}
                ]}
                """);
        replaceDocuments(transitPolicyId, """
                {"documents": [
                  {"documentId": 1, "requirement": "REQUIRED", "govCheck": false,
                   "validityText": "최근 1개월 이내 발급", "sourceText": "주민등록등본(최근 1개월 이내 발급)"},
                  {"documentId": 13, "requirement": "OPTIONAL", "govCheck": false, "sourceText": "통장 사본"}
                ]}
                """);
    }

    @Test
    void 공통_서류는_한_번만_보여주고_유효기간이_다르면_경고한다() throws Exception {
        myDocuments(7L, rentPolicyId + "," + transitPolicyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(3)))
                .andExpect(jsonPath("$.data.items[0].documentId").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("주민등록등본"))
                .andExpect(jsonPath("$.data.items[0].issuer").value("정부24"))
                .andExpect(jsonPath("$.data.items[0].policies", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].policies[0].policyId").value(rentPolicyId))
                .andExpect(jsonPath("$.data.items[0].policies[0].name").value("청년 월세 지원 (예시)"))
                .andExpect(jsonPath("$.data.items[0].policies[1].validityText").value("최근 1개월 이내 발급"))
                .andExpect(jsonPath("$.data.items[0].checked").value(false))
                .andExpect(jsonPath("$.data.items[1].documentId").value(11))
                .andExpect(jsonPath("$.data.items[2].documentId").value(13))
                .andExpect(jsonPath("$.data.warnings", hasSize(1)))
                .andExpect(jsonPath("$.data.warnings[0].documentId").value(1))
                .andExpect(jsonPath("$.data.warnings[0].message")
                        .value("정책마다 발급 유효기간이 달라요. 가장 짧은 기준(최근 1개월 이내 발급)에 맞춰 준비하세요."))
                .andExpect(jsonPath("$.data.readiness.checked").value(0))
                .andExpect(jsonPath("$.data.readiness.total").value(2));
    }

    @Test
    void 공통_서류는_모든_정책에서_체크해야_준비된_것으로_본다() throws Exception {
        check(7L, rentPolicyId, 1);
        myDocuments(7L, rentPolicyId + "," + transitPolicyId)
                .andExpect(jsonPath("$.data.items[0].checked").value(false))
                .andExpect(jsonPath("$.data.items[0].policies[0].checked").value(true))
                .andExpect(jsonPath("$.data.readiness.checked").value(0));

        check(7L, transitPolicyId, 1);
        myDocuments(7L, rentPolicyId + "," + transitPolicyId)
                .andExpect(jsonPath("$.data.items[0].checked").value(true))
                .andExpect(jsonPath("$.data.readiness.checked").value(1))
                .andExpect(jsonPath("$.data.readiness.rate").value(50.0));
    }

    @Test
    void 정책을_지정하지_않으면_서류를_챙기고_있는_정책을_모은다() throws Exception {
        myDocuments(7L, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)))
                .andExpect(jsonPath("$.data.readiness.total").value(0));

        check(7L, transitPolicyId, 13);
        myDocuments(7L, null)
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].policies[0].policyId").value(transitPolicyId))
                .andExpect(jsonPath("$.data.warnings", hasSize(0)));
    }

    /** 관심 정책은 담는 개수에 제한이 없어, 모두 읽으면 한 회원이 서버 메모리를 다 쓸 수 있다. */
    @Test
    void 정책을_지정하지_않으면_앞에서부터_200개까지만_모은다() throws Exception {
        List<Long> favorites = new ArrayList<>(LongStream.rangeClosed(900_001, 900_199).boxed().toList());
        favorites.add(rentPolicyId);
        favorites.add(transitPolicyId);
        given(memberPolicyListReader.favoritePolicyIds(7L)).willReturn(favorites);

        myDocuments(7L, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groups", hasSize(1)))
                .andExpect(jsonPath("$.data.groups[0].policyId").value(rentPolicyId));
    }

    @Test
    void 정책별_묶음은_마감_D_day와_서류별_구분_설명_준비_여부를_준다() throws Exception {
        long scholarshipId = insertPolicy("국가장학금 (예시)", "한국장학재단",
                LocalDateTime.of(2026, 11, 24, 9, 0), LocalDateTime.of(2026, 12, 22, 18, 0));
        replaceDocuments(scholarshipId, """
                {"documents": [
                  {"documentId": 1, "requirement": "REQUIRED", "govCheck": true, "sourceText": "주민등록등본"},
                  {"documentId": 13, "requirement": "REQUIRED", "govCheck": false,
                   "validityText": "최근 1개월 이내 발급", "sourceText": "통장 사본(최근 1개월 이내 발급)"},
                  {"documentId": 3, "requirement": "CONDITIONAL", "conditionText": "부모와 주민등록이 분리된 경우",
                   "conditionRule": {"field": "separateHousehold", "operator": "EQ", "value": true},
                   "govCheck": false, "sourceText": "가족관계증명서(해당자에 한함)"}
                ]}
                """);
        check(7L, scholarshipId, 13);

        myDocuments(7L, scholarshipId + "," + rentPolicyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groups", hasSize(2)))
                .andExpect(jsonPath("$.data.groups[0].policyId").value(scholarshipId))
                .andExpect(jsonPath("$.data.groups[0].name").value("국가장학금 (예시)"))
                .andExpect(jsonPath("$.data.groups[0].applyEndAt").value("2026-12-22T18:00:00+09:00"))
                .andExpect(jsonPath("$.data.groups[0].daysLeft").value(5))
                .andExpect(jsonPath("$.data.groups[0].deadlineSoon").value(true))
                .andExpect(jsonPath("$.data.groups[0].readiness.checked").value(1))
                .andExpect(jsonPath("$.data.groups[0].readiness.total").value(2))
                .andExpect(jsonPath("$.data.groups[0].readiness.rate").value(50.0))
                .andExpect(jsonPath("$.data.groups[0].documents", hasSize(3)))
                .andExpect(jsonPath("$.data.groups[0].documents[0].name").value("주민등록등본"))
                .andExpect(jsonPath("$.data.groups[0].documents[0].requirementLabel").value("필수"))
                .andExpect(jsonPath("$.data.groups[0].documents[0].description")
                        .value("행정정보 공동이용에 동의하면 담당 공무원이 확인해요"))
                .andExpect(jsonPath("$.data.groups[0].documents[0].issuer").value("정부24"))
                .andExpect(jsonPath("$.data.groups[0].documents[1].description").value("최근 1개월 이내 발급"))
                .andExpect(jsonPath("$.data.groups[0].documents[1].checked").value(true))
                .andExpect(jsonPath("$.data.groups[0].documents[2].requirement").value("CONDITIONAL"))
                .andExpect(jsonPath("$.data.groups[0].documents[2].requirementLabel").value("조건부"))
                .andExpect(jsonPath("$.data.groups[0].documents[2].description").value("부모와 주민등록이 분리된 경우"))
                .andExpect(jsonPath("$.data.groups[0].documents[2].myNeed").value(true))
                .andExpect(jsonPath("$.data.groups[0].documents[2].checked").value(false))
                .andExpect(jsonPath("$.data.groups[1].policyId").value(rentPolicyId))
                .andExpect(jsonPath("$.data.groups[1].applyEndAt").value(nullValue()))
                .andExpect(jsonPath("$.data.groups[1].daysLeft").value(nullValue()))
                .andExpect(jsonPath("$.data.groups[1].deadlineSoon").value(false))
                .andExpect(jsonPath("$.data.groups[1].readiness.total").value(2))
                .andExpect(jsonPath("$.data.items", hasSize(4)));
    }

    @Test
    void 시각_없이_날짜만_있는_마감은_그날_끝으로_준다() throws Exception {
        long endsToday = insertPolicy("오늘 마감 정책 (예시)", null, null, LocalDateTime.of(2026, 12, 17, 0, 0));
        replaceDocuments(endsToday, """
                {"documents": [{"documentId": 1, "requirement": "REQUIRED", "govCheck": false, "sourceText": "주민등록등본"}]}
                """);

        myDocuments(7L, String.valueOf(endsToday))
                .andExpect(jsonPath("$.data.groups[0].applyEndAt").value("2026-12-17T23:59:59+09:00"))
                .andExpect(jsonPath("$.data.groups[0].daysLeft").value(0))
                .andExpect(jsonPath("$.data.groups[0].deadlineSoon").value(true));
    }

    @Test
    void 정책을_지정하지_않으면_신청_중인_정책과_관심_정책도_모은다() throws Exception {
        long emptyPolicyId = insertPolicy("서류 없는 정책 (예시)");
        given(memberPolicyListReader.trackedPolicies(7L))
                .willReturn(List.of(new TrackedPolicy(transitPolicyId, PolicyOrigin.APPLYING)));
        given(memberPolicyListReader.favoritePolicyIds(7L)).willReturn(List.of(emptyPolicyId, rentPolicyId, transitPolicyId));

        myDocuments(7L, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groups", hasSize(2)))
                .andExpect(jsonPath("$.data.groups[0].policyId").value(transitPolicyId))
                .andExpect(jsonPath("$.data.groups[1].policyId").value(rentPolicyId))
                .andExpect(jsonPath("$.data.items", hasSize(3)));
    }

    @Test
    void 정책을_지정하지_않으면_이미_받는_중인_정책은_빼고_모은다() throws Exception {
        given(memberPolicyListReader.trackedPolicies(7L)).willReturn(List.of(
                new TrackedPolicy(rentPolicyId, PolicyOrigin.RECEIVING),
                new TrackedPolicy(transitPolicyId, PolicyOrigin.APPLYING)));

        myDocuments(7L, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groups", hasSize(1)))
                .andExpect(jsonPath("$.data.groups[0].policyId").value(transitPolicyId));
    }

    @Test
    void 없는_정책_ID는_건너뛴다() throws Exception {
        myDocuments(7L, rentPolicyId + ",999999")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)));
    }

    @Test
    void 정책_ID_형식이_틀리면_400() throws Exception {
        myDocuments(7L, "12,abc")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("policyIds"));
    }

    @Test
    void 비로그인이면_401() throws Exception {
        mockMvc.perform(get("/api/v1/me/documents"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    private ResultActions myDocuments(long memberId, String policyIds) throws Exception {
        var request = get("/api/v1/me/documents").with(member(memberId));
        if (policyIds != null) {
            request.param("policyIds", policyIds);
        }
        return mockMvc.perform(request);
    }

    private void check(long memberId, long policyId, long documentId) throws Exception {
        mockMvc.perform(put("/api/v1/me/policies/{policyId}/documents/{documentId}", policyId, documentId)
                        .with(member(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"checked\": true}"))
                .andExpect(status().isOk());
    }

    private void replaceDocuments(long policyId, String body) throws Exception {
        mockMvc.perform(put("/api/v1/admin/policies/{policyId}/documents", policyId)
                        .with(editor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }
}
