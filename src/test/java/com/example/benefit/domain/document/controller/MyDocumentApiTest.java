package com.example.benefit.domain.document.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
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
