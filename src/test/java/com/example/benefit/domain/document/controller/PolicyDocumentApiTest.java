package com.example.benefit.domain.document.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

class PolicyDocumentApiTest extends ApiTestSupport {

    /** 서류 마스터 시드 id: 1 주민등록등본, 3 가족관계증명서, 11 임대차계약서 사본, 12 월세 이체 내역 */
    private static final String MONTHLY_RENT_DOCUMENTS = """
            {
              "documents": [
                {"documentId": 11, "requirement": "REQUIRED", "govCheck": false, "sourceText": "임대차계약서 사본 1부"},
                {"documentId": 12, "requirement": "REQUIRED", "govCheck": false, "validityText": "최근 3개월",
                 "sourceText": "최근 3개월 월세 이체 내역"},
                {"documentId": 3, "requirement": "CONDITIONAL", "conditionText": "부모와 주민등록이 분리된 경우",
                 "conditionRule": {"field": "separateHousehold", "operator": "EQ", "value": true},
                 "govCheck": false, "sourceText": "가족관계증명서(해당자에 한함)"},
                {"documentId": 1, "requirement": "REQUIRED", "govCheck": true,
                 "sourceText": "주민등록등본(행정정보 공동이용 동의 시 생략)"}
              ]
            }
            """;

    @Autowired
    private JsonMapper jsonMapper;

    private long policyId;

    @BeforeEach
    void setUp() throws Exception {
        policyId = insertPolicy("청년 월세 지원 (예시)");
        replaceDocuments(policyId, MONTHLY_RENT_DOCUMENTS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value(policyId))
                .andExpect(jsonPath("$.data.documents").value(4));
    }

    @Test
    void 비로그인이면_서류와_발급처만_주고_개인_값은_null() throws Exception {
        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value(policyId))
                .andExpect(jsonPath("$.data.items", hasSize(4)))
                .andExpect(jsonPath("$.data.items[0].documentId").value(11))
                .andExpect(jsonPath("$.data.items[0].name").value("임대차계약서 사본"))
                .andExpect(jsonPath("$.data.items[0].issuer").value("본인 보관"))
                .andExpect(jsonPath("$.data.items[0].myNeed").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].checked").value(nullValue()))
                .andExpect(jsonPath("$.data.items[1].validityText").value("최근 3개월"))
                .andExpect(jsonPath("$.data.items[2].requirement").value("CONDITIONAL"))
                .andExpect(jsonPath("$.data.items[2].conditionText").value("부모와 주민등록이 분리된 경우"))
                .andExpect(jsonPath("$.data.items[2].issueUrl").value("https://efamily.scourt.go.kr"))
                .andExpect(jsonPath("$.data.items[3].govCheck").value(true))
                .andExpect(jsonPath("$.data.items[3].validityText").value(nullValue()))
                .andExpect(jsonPath("$.data.items[3].notice").value(nullValue()))
                .andExpect(jsonPath("$.data.readiness").value(nullValue()));
    }

    @Test
    void 조건에_해당하지_않는_조건부_서류는_내게_필요_false이고_준비율에서_빠진다() throws Exception {
        given(memberProfileReader.read(7L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of("separateHousehold", false))));

        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId).with(member(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].myNeed").value(true))
                .andExpect(jsonPath("$.data.items[0].checked").value(false))
                .andExpect(jsonPath("$.data.items[2].myNeed").value(false))
                .andExpect(jsonPath("$.data.items[3].myNeed").value(true))
                .andExpect(jsonPath("$.data.readiness.checked").value(0))
                .andExpect(jsonPath("$.data.readiness.total").value(2))
                .andExpect(jsonPath("$.data.readiness.rate").value(0.0));
    }

    @Test
    void 프로필_값을_모르면_조건부_서류도_내게_필요로_본다() throws Exception {
        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId).with(member(7L)))
                .andExpect(jsonPath("$.data.items[2].myNeed").value(true))
                .andExpect(jsonPath("$.data.readiness.total").value(3));
    }

    @Test
    void 서류_체크를_저장하면_준비율이_바뀌고_같은_요청을_반복해도_결과가_같다() throws Exception {
        given(memberProfileReader.read(7L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of("separateHousehold", false))));

        for (int attempt = 0; attempt < 2; attempt++) {
            check(7L, policyId, 12, true)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.policyId").value(policyId))
                    .andExpect(jsonPath("$.data.documentId").value(12))
                    .andExpect(jsonPath("$.data.checked").value(true))
                    .andExpect(jsonPath("$.data.readiness.checked").value(1))
                    .andExpect(jsonPath("$.data.readiness.total").value(2))
                    .andExpect(jsonPath("$.data.readiness.rate").value(50.0));
        }

        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId).with(member(7L)))
                .andExpect(jsonPath("$.data.items[1].checked").value(true));

        check(7L, policyId, 12, false)
                .andExpect(jsonPath("$.data.readiness.checked").value(0));

        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId).with(member(8L)))
                .andExpect(jsonPath("$.data.items[1].checked").value(false));
    }

    @Test
    void 공무원확인_서류는_체크해도_준비율에_들어가지_않는다() throws Exception {
        check(7L, policyId, 1, true)
                .andExpect(jsonPath("$.data.readiness.checked").value(0))
                .andExpect(jsonPath("$.data.readiness.total").value(3))
                .andExpect(jsonPath("$.data.readiness.rate").value(0.0));

        check(7L, policyId, 11, true)
                .andExpect(jsonPath("$.data.readiness.rate").value(33.3));
    }

    @Test
    void 정책에_없는_서류를_체크하면_404_NOT_FOUND() throws Exception {
        check(7L, policyId, 2, true)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void 서류_체크는_로그인과_checked_값이_필요하다() throws Exception {
        mockMvc.perform(put("/api/v1/me/policies/{policyId}/documents/{documentId}", policyId, 11)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"checked\": true}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(put("/api/v1/me/policies/{policyId}/documents/{documentId}", policyId, 11)
                        .with(member(7L))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("checked"))
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("REQUIRED"));
    }

    @Test
    void 없는_정책의_체크리스트는_404_POLICY_NOT_FOUND() throws Exception {
        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));
    }

    @Test
    void 정규화는_서류_전체를_교체하고_모호한_문구에는_기관_확인_필요를_붙인다() throws Exception {
        replaceDocuments(policyId, """
                {"documents": [
                  {"documentId": 13, "requirement": "OPTIONAL", "govCheck": false, "needsAgencyCheck": true,
                   "sourceText": "기타 필요 서류"}
                ]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.documents").value(1));

        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId).with(member(7L)))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].name").value("통장 사본"))
                .andExpect(jsonPath("$.data.items[0].myNeed").value(false))
                .andExpect(jsonPath("$.data.items[0].notice").value("기관 확인 필요"))
                .andExpect(jsonPath("$.data.readiness.total").value(0))
                .andExpect(jsonPath("$.data.readiness.rate").value(nullValue()));
    }

    @Test
    void 정규화_입력이_잘못되면_오류를_준다() throws Exception {
        replaceDocuments(policyId, """
                {"documents": [{"documentId": 9999, "requirement": "REQUIRED", "govCheck": false, "sourceText": "x"}]}
                """)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("documents[0].documentId"));

        replaceDocuments(policyId, """
                {"documents": [
                  {"documentId": 1, "requirement": "REQUIRED", "govCheck": false, "sourceText": "a"},
                  {"documentId": 1, "requirement": "OPTIONAL", "govCheck": false, "sourceText": "b"}
                ]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].reason").value("DUPLICATE"));

        replaceDocuments(policyId, """
                {"documents": [{"documentId": 3, "requirement": "REQUIRED", "govCheck": false, "sourceText": "a",
                  "conditionRule": {"field": "separateHousehold", "operator": "EQ", "value": true}}]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("documents[0].conditionRule"));

        replaceDocuments(policyId, """
                {"documents": [{"documentId": 3, "requirement": "CONDITIONAL", "govCheck": false, "sourceText": "a",
                  "conditionRule": {"field": "householdSize", "operator": "IN", "value": 3}}]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("documents[0].conditionRule.value"));

        // 잘못 적은 이름은 비교할 값이 늘 비어 모두에게 '내게 필요'가 된다. 쓸 수 있는 이름을 알려준다
        replaceDocuments(policyId, """
                {"documents": [{"documentId": 3, "requirement": "CONDITIONAL", "govCheck": false, "sourceText": "a",
                  "conditionRule": {"field": "disabilty", "operator": "EQ", "value": true}}]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("documents[0].conditionRule.field"))
                .andExpect(jsonPath("$.error.fieldErrors[0].message").value(containsString("disability")));

        replaceDocuments(policyId, """
                {"documents": [{"documentId": 3, "requirement": "MAYBE", "govCheck": false, "sourceText": "a"}]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId))
                .andExpect(jsonPath("$.data.items", hasSize(4)));
    }

    @Test
    void 운영자는_저장된_서류를_조건_규칙까지_저장_요청과_같은_모양으로_본다() throws Exception {
        getSavedDocuments(policyId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value(policyId))
                .andExpect(jsonPath("$.data.documents", hasSize(4)))
                .andExpect(jsonPath("$.data.documents[*].documentId", contains(11, 12, 3, 1)))
                .andExpect(jsonPath("$.data.documents[1].validityText").value("최근 3개월"))
                .andExpect(jsonPath("$.data.documents[1].conditionRule").value(nullValue()))
                .andExpect(jsonPath("$.data.documents[2].name").value("가족관계증명서"))
                .andExpect(jsonPath("$.data.documents[2].requirement").value("CONDITIONAL"))
                .andExpect(jsonPath("$.data.documents[2].conditionText").value("부모와 주민등록이 분리된 경우"))
                .andExpect(jsonPath("$.data.documents[2].conditionRule.field").value("separateHousehold"))
                .andExpect(jsonPath("$.data.documents[2].conditionRule.operator").value("EQ"))
                .andExpect(jsonPath("$.data.documents[2].conditionRule.value").value(true))
                .andExpect(jsonPath("$.data.documents[2].needsAgencyCheck").value(false))
                .andExpect(jsonPath("$.data.documents[3].govCheck").value(true))
                .andExpect(jsonPath("$.data.documents[3].sourceText").value("주민등록등본(행정정보 공동이용 동의 시 생략)"));
    }

    @Test
    void 조회한_서류를_그대로_저장해도_조건_규칙이_지워지지_않는다() throws Exception {
        replaceDocuments(policyId, """
                {"documents": [
                  {"documentId": 3, "requirement": "CONDITIONAL", "govCheck": false, "sourceText": "a",
                   "conditionRule": {"field": "employmentStatus", "operator": "IN", "value": ["EMPLOYED", "STUDENT"]}},
                  {"documentId": 11, "requirement": "CONDITIONAL", "govCheck": false, "sourceText": "b",
                   "needsAgencyCheck": true,
                   "conditionRule": {"field": "householdSize", "operator": "GTE", "value": 3}}
                ]}
                """).andExpect(status().isOk());
        String before = savedDocuments(policyId);

        replaceDocuments(policyId, before).andExpect(status().isOk());

        assertThat(savedDocuments(policyId)).isEqualTo(before)
                .contains("[\"EMPLOYED\",\"STUDENT\"]", "\"GTE\"", "\"needsAgencyCheck\":true");
    }

    @Test
    void 저장된_서류가_없으면_빈_목록이고_없는_정책은_404() throws Exception {
        getSavedDocuments(insertPolicy("서류 없는 정책 (예시)"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.documents", hasSize(0)));

        getSavedDocuments(999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));
    }

    @Test
    void 운영자는_고를_수_있는_서류_목록을_본다() throws Exception {
        mockMvc.perform(get("/api/v1/admin/documents").with(editor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.documents[0].documentId").value(1))
                .andExpect(jsonPath("$.data.documents[0].name").value("주민등록등본"))
                .andExpect(jsonPath("$.data.documents[0].issuer").isNotEmpty())
                .andExpect(jsonPath("$.data.documents[?(@.documentId == 13)].name", contains("통장 사본")));
    }

    @Test
    void 운영자_서류_조회는_운영자만_부를_수_있다() throws Exception {
        for (String path : List.of("/api/v1/admin/policies/" + policyId + "/documents", "/api/v1/admin/documents")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(member(7L))).andExpect(status().isUnauthorized());
        }
    }

    private ResultActions getSavedDocuments(long policyId) throws Exception {
        return mockMvc.perform(get("/api/v1/admin/policies/{policyId}/documents", policyId).with(editor()));
    }

    /** 조회 응답의 data(JSON 그대로). 저장 요청 본문으로 다시 쓸 수 있어야 한다. */
    private String savedDocuments(long policyId) throws Exception {
        String body = getSavedDocuments(policyId).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return jsonMapper.readTree(body).get("data").toString();
    }

    @Test
    void 서류_목록을_바꾼_운영자가_감사_로그에_남는다() {
        assertThat(jdbcClient.sql("""
                        SELECT actor, detail FROM audit_logs
                        WHERE action = 'POLICY_DOCUMENTS_REPLACED' AND target_type = 'POLICY' AND target_id = :id
                        """).param("id", String.valueOf(policyId)).query().listOfRows())
                .singleElement().satisfies(log -> assertThat(log)
                        .containsEntry("actor", "operator-1").containsEntry("detail", "documents=4"));
    }

    private ResultActions replaceDocuments(long policyId, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/admin/policies/{policyId}/documents", policyId)
                .with(editor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions check(long memberId, long policyId, long documentId, boolean checked) throws Exception {
        return mockMvc.perform(put("/api/v1/me/policies/{policyId}/documents/{documentId}", policyId, documentId)
                .with(member(memberId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"checked\": " + checked + "}"));
    }
}
