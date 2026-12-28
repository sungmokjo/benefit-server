package com.example.benefit.domain.document.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.collection.entity.CollectionSource;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter;
import com.example.benefit.domain.collection.repository.CollectedPolicyWriter.Result;
import com.example.benefit.domain.collection.service.PolicyDraft;
import com.example.benefit.support.ApiTestSupport;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** 수집한 원문으로 정책 서류 목록을 채우고, 운영자가 저장한 목록은 지키는지 본다. */
class PolicyDocumentAutoFillTest extends ApiTestSupport {

    private static final String FILL = "/api/v1/admin/policy-documents/auto-fill";

    @Autowired
    private CollectedPolicyWriter writer;

    @Test
    void 수집하면_정책의_서류_목록이_채워져_조회된다() throws Exception {
        long policyId = collect("A100", """
                신청서
                통장사본
                가족관계증명서(해당자에 한함)
                주민등록초본(신청일로부터 1개월 이내 발급분)

                [담당 공무원이 확인하는 서류]
                주민등록표등본""");

        checklist(policyId)
                .andExpect(jsonPath("$.data.items[*].name",
                        contains("통장 사본", "가족관계증명서", "주민등록초본", "주민등록등본", "그 밖의 서류")))
                .andExpect(jsonPath("$.data.items[*].requirement",
                        contains("REQUIRED", "CONDITIONAL", "REQUIRED", "REQUIRED", "CONDITIONAL")))
                .andExpect(jsonPath("$.data.items[0].documentId").value(documentId("통장 사본")))
                .andExpect(jsonPath("$.data.items[0].sourceText").value("통장사본"))
                .andExpect(jsonPath("$.data.items[1].conditionText").value("해당자에 한함"))
                .andExpect(jsonPath("$.data.items[2].validityText").value("신청일로부터 1개월 이내 발급분"))
                .andExpect(jsonPath("$.data.items[3].govCheck").value(true))
                .andExpect(jsonPath("$.data.items[4].conditionText").value("신청서"))
                .andExpect(jsonPath("$.data.items[4].issuer").value(nullValue()))
                .andExpect(jsonPath("$.data.items[4].notice").value("기관 확인 필요"));
    }

    @Test
    void 원문이_바뀌면_목록도_바뀌고_회원의_준비_체크는_남는다() throws Exception {
        long policyId = collect("A100", "통장사본, 재학증명서");
        long bankbook = documentId("통장 사본");
        mockMvc.perform(put("/api/v1/me/policies/{policyId}/documents/{documentId}", policyId, bankbook).with(member(7L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"checked\": true}"))
                .andExpect(status().isOk());

        assertThat(collect("A100", "통장사본, 졸업증명서")).isEqualTo(policyId);

        mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId).with(member(7L)))
                .andExpect(jsonPath("$.data.items[*].name", contains("통장 사본", "졸업증명서")))
                .andExpect(jsonPath("$.data.items[*].checked", contains(true, false)));

        collect("A100", "해당없음");
        checklist(policyId).andExpect(jsonPath("$.data.items", hasSize(0)));
        collect("A100", null);
        checklist(policyId).andExpect(jsonPath("$.data.items", hasSize(0)));
    }

    @Test
    void 구비서류_자리에_서류가_없으면_신청_방법_글에_적힌_서류로_채운다() throws Exception {
        long policyId = collectDraft("A100", draft("A100", "해당없음").toBuilder().applyMethodText("○ 방문 신청\n - 구비서류 : 신분증, 통장사본").build());

        checklist(policyId)
                .andExpect(jsonPath("$.data.items[*].name", contains("신분증 사본", "통장 사본")))
                .andExpect(jsonPath("$.data.items[*].requirement", contains("REQUIRED", "REQUIRED")));

        collectDraft("A100", draft("A100", "해당없음").toBuilder().applyMethodText("○ 방문 신청\n - 구비서류 : 재학증명서").build());
        checklist(policyId).andExpect(jsonPath("$.data.items[*].name", contains("재학증명서")));

        collectDraft("A100", draft("A100", "졸업증명서").toBuilder().applyMethodText("○ 방문 신청\n - 구비서류 : 재학증명서").build());
        checklist(policyId).andExpect(jsonPath("$.data.items[*].name", contains("졸업증명서")));
    }

    @Test
    void 이미_수집한_정책도_신청_방법_글에_적힌_서류로_한꺼번에_채운다() throws Exception {
        long policyId = storedPolicy("보훈예우수당", null);
        jdbcClient.sql("UPDATE policies SET apply_method_text = '신분증 및 통장사본 지참하여 읍면동 방문' WHERE id = :id").param("id", policyId).update();

        fillAll().andExpect(jsonPath("$.data.filled").value(1));

        checklist(policyId).andExpect(jsonPath("$.data.items[*].name", contains("신분증 사본", "통장 사본")));
        fillAll().andExpect(jsonPath("$.data.filled").value(0));
    }

    @Test
    void 같은_내용을_다시_수집하면_목록을_다시_쓰지_않는다() {
        long policyId = collect("A100", "통장사본, 재학증명서");
        List<Long> rows = rowIds(policyId);

        collect("A100", "통장사본, 재학증명서");

        assertThat(rowIds(policyId)).hasSize(2).isEqualTo(rows);
    }

    @Test
    void 운영자가_저장한_목록은_비운_것이라도_수집과_일괄_채우기가_바꾸지_않는다() throws Exception {
        long edited = collect("A100", "통장사본, 재학증명서");
        long emptied = collect("A200", "통장사본");
        save(edited, "{\"documents\": [{\"documentId\": %d, \"requirement\": \"REQUIRED\", \"govCheck\": false, \"sourceText\": \"성적증명서 1부\"}]}"
                .formatted(documentId("성적증명서")));
        save(emptied, "{\"documents\": []}");

        collect("A100", "통장사본, 졸업증명서");
        collect("A200", "통장사본, 졸업증명서");
        fillAll().andExpect(jsonPath("$.data.filled").value(0)).andExpect(jsonPath("$.data.operatorKept").value(2));

        checklist(edited).andExpect(jsonPath("$.data.items[*].name", contains("성적증명서")));
        checklist(emptied).andExpect(jsonPath("$.data.items", hasSize(0)));
    }

    @Test
    void 이미_수집한_정책을_한꺼번에_채우고_다시_불러도_결과가_같다() throws Exception {
        // 묶음(200개)을 넘겨도 빠짐없이 채운다
        List<Long> policyIds = IntStream.range(0, 201).mapToObj(i -> storedPolicy("정책 " + i, "통장사본")).toList();
        long withoutDocuments = storedPolicy("서류 없는 정책", null);

        fillAll()
                .andExpect(jsonPath("$.data.policies").value(202))
                .andExpect(jsonPath("$.data.filled").value(201))
                .andExpect(jsonPath("$.data.operatorKept").value(0));

        checklist(policyIds.getFirst()).andExpect(jsonPath("$.data.items[*].name", contains("통장 사본")));
        checklist(policyIds.getLast()).andExpect(jsonPath("$.data.items[*].name", contains("통장 사본")));
        checklist(withoutDocuments).andExpect(jsonPath("$.data.items", hasSize(0)));
        List<Long> rows = rowIds(policyIds.getLast());

        fillAll().andExpect(jsonPath("$.data.policies").value(202)).andExpect(jsonPath("$.data.filled").value(0));

        assertThat(rowIds(policyIds.getLast())).isEqualTo(rows);
        assertThat(auditLogs("POLICY_DOCUMENTS", "ALL"))
                .containsExactly("operator-1 POLICY_DOCUMENTS_FILLED", "operator-1 POLICY_DOCUMENTS_FILLED");
    }

    @Test
    void 만든_쪽을_모르는_목록은_그대로_둔다() throws Exception {
        long policyId = storedPolicy("청년 월세 지원", "통장사본");
        jdbcClient.sql("""
                        INSERT INTO policy_documents (policy_id, document_id, requirement, gov_check, source_text, sort_order)
                        VALUES (:policyId, :documentId, 'REQUIRED', FALSE, '재학증명서', 0)
                        """)
                .param("policyId", policyId)
                .param("documentId", documentId("재학증명서"))
                .update();

        fillAll().andExpect(jsonPath("$.data.operatorKept").value(1));

        checklist(policyId).andExpect(jsonPath("$.data.items[*].name", contains("재학증명서")));
    }

    @Test
    void 다른_원천의_정책에_합친_원문으로는_채우지_않는다() throws Exception {
        long policyId = collect("A100", "통장사본");

        PolicyDraft sameFromOtherSource = draft("A100", "재학증명서");
        assertThat(writer.upsert(CollectionSource.BOKJIRO_CENTRAL, "W1", sameFromOtherSource)).isEqualTo(Result.MERGED);
        assertThat(writer.upsert(CollectionSource.BOKJIRO_CENTRAL, "W1", sameFromOtherSource)).isEqualTo(Result.UNCHANGED);

        checklist(policyId).andExpect(jsonPath("$.data.items[*].name", contains("통장 사본")));
    }

    @Test
    void 회원은_일괄_채우기를_부를_수_없다() throws Exception {
        mockMvc.perform(post(FILL).with(member(1L))).andExpect(status().isUnauthorized());
        mockMvc.perform(post(FILL)).andExpect(status().isUnauthorized());
    }

    private long collect(String sourcePolicyId, String documentsText) {
        return collectDraft(sourcePolicyId, draft(sourcePolicyId, documentsText));
    }

    private long collectDraft(String sourcePolicyId, PolicyDraft draft) {
        writer.upsert(CollectionSource.GOV24, sourcePolicyId, draft);
        return jdbcClient.sql("SELECT id FROM policies WHERE source = 'GOV24' AND source_policy_id = :id")
                .param("id", sourcePolicyId)
                .query(Long.class).single();
    }

    private static PolicyDraft draft(String sourcePolicyId, String documentsText) {
        return PolicyDraft.builder().name("청년 지원 " + sourcePolicyId).organization("국토교통부").documentsText(documentsText).build();
    }

    /** 자동 채우기를 만들기 전에 수집해 둔 정책 */
    private long storedPolicy(String name, String documentsText) {
        long policyId = insertPolicy(name);
        jdbcClient.sql("UPDATE policies SET documents_text = :text WHERE id = :id")
                .param("text", documentsText)
                .param("id", policyId)
                .update();
        return policyId;
    }

    private List<Long> rowIds(long policyId) {
        return jdbcClient.sql("SELECT id FROM policy_documents WHERE policy_id = :policyId ORDER BY id")
                .param("policyId", policyId)
                .query(Long.class).list();
    }

    private ResultActions checklist(long policyId) throws Exception {
        return mockMvc.perform(get("/api/v1/policies/{policyId}/documents", policyId)).andExpect(status().isOk());
    }

    private ResultActions fillAll() throws Exception {
        return mockMvc.perform(post(FILL).with(editor())).andExpect(status().isOk());
    }

    private void save(long policyId, String body) throws Exception {
        mockMvc.perform(put("/api/v1/admin/policies/{policyId}/documents", policyId).with(editor())
                        .contentType(MediaType.APPLICATION_JSON).content(body.getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isOk());
    }
}
