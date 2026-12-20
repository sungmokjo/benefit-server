package com.example.benefit.domain.documentreview.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.domain.documentreview.repository.DocumentReviewRepository;
import com.example.benefit.domain.documentreview.service.DocumentReviewProcessor;
import com.example.benefit.domain.documentreview.service.DocumentFileType;
import com.example.benefit.domain.documentreview.service.OcrEngine;
import com.example.benefit.domain.documentreview.service.OcrResult;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

class DocumentReviewApiTest extends ApiTestSupport {

    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] PDF = "%PDF-1.7\n".getBytes();

    /** 서류 원문(가상의 인물, 형식만 맞춘 번호). */
    private static final String RESIDENT_COPY = """
            주민등록표 (등본)
            성명: 홍길동
            1 본인 홍길동 900101-1234567
            2 배우자 김영희 920202-2345678
            3 자녀 홍철수 200303-3456789
            발급일: 2026.12.10
            """;

    @MockitoBean
    OcrEngine ocrEngine;

    @Autowired
    DocumentReviewProcessor processor;

    @Autowired
    DocumentReviewRepository reviewRepository;

    @Test
    void 업로드_동의가_없으면_403이다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");

        submit(1L, PNG, policyId, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("UPLOAD_CONSENT_REQUIRED"));
    }

    @Test
    void 건강_정보_서류를_고르고_민감정보_동의가_없으면_403이다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        agree(1L, "DOCUMENT_UPLOAD");

        submit(1L, PNG, policyId, documentId("진단서"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SENSITIVE_CONSENT_REQUIRED"));
    }

    @Test
    void 없는_정책이면_404다() throws Exception {
        agree(1L, "DOCUMENT_UPLOAD");

        submit(1L, PNG, 999_999L, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("POLICY_NOT_FOUND"));
    }

    @Test
    void 허용하지_않는_형식이면_415다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        agree(1L, "DOCUMENT_UPLOAD");

        submit(1L, "hello".getBytes(), policyId, null)
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_FILE_TYPE"));
    }

    @Test
    void 파일이_10MB를_넘으면_413이다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        agree(1L, "DOCUMENT_UPLOAD");
        byte[] large = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(PDF, 0, large, 0, PDF.length);

        submit(1L, large, policyId, null)
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.error.code").value("FILE_TOO_LARGE"));
    }

    @Test
    void 보관_기간이_범위를_벗어나면_400이다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        agree(1L, "DOCUMENT_UPLOAD");

        mockMvc.perform(request(1L, PNG, policyId, null).param("retentionDays", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("retentionDays"));
    }

    @Test
    void 올리면_202와_처리_중_상태를_준다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        agree(1L, "DOCUMENT_UPLOAD");

        submit(1L, PNG, policyId, null)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.reviewId").isNumber())
                .andExpect(jsonPath("$.data.status").value("PROCESSING"));

        Map<String, Object> row = jdbcClient.sql("SELECT * FROM document_reviews WHERE member_id = 1").query().singleRow();
        assertThat(row.get("STATUS")).isEqualTo("PROCESSING");
        assertThat(row.get("EXPIRES_AT").toString()).startsWith("2027-01-16");
    }

    @Test
    void 검토하면_번호를_가리고_규칙_검사_결과를_남긴다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        insertPolicyDocument(policyId, documentId("주민등록등본"), "REQUIRED", "발급일로부터 3개월 이내", 1);
        insertPolicyDocument(policyId, documentId("통장 사본"), "REQUIRED", null, 2);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null, Map.of(), 3, null)));
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult(RESIDENT_COPY, 0.95));
        long reviewId = pendingReview(1L, policyId, null);

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.documentType.name").value("주민등록등본"))
                .andExpect(jsonPath("$.data.documentType.confidence").value(0.9))
                .andExpect(jsonPath("$.data.masked").value(true))
                .andExpect(jsonPath("$.data.result").value("MISSING"))
                .andExpect(jsonPath("$.data.findings", hasSize(3)))
                .andExpect(jsonPath("$.data.findings[0].check").value("ISSUE_DATE"))
                .andExpect(jsonPath("$.data.findings[0].result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.findings[1].check").value("HOUSEHOLD_SIZE"))
                .andExpect(jsonPath("$.data.findings[1].result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.findings[2].check").value("MISSING_FROM_CHECKLIST"))
                .andExpect(jsonPath("$.data.findings[2].result").value("MISSING"))
                .andExpect(jsonPath("$.data.findings[2].message").value("아직 준비하지 않은 필수 서류가 있어요: 통장 사본"))
                .andExpect(jsonPath("$.data.expiresAt").value("2027-01-16T10:00:00+09:00"));

        String maskedText = reviewRepository.findById(reviewId).orElseThrow().getMaskedText();
        assertThat(maskedText).contains("900101-1******").doesNotContain("1234567");
    }

    @Test
    void 가구원_수가_다르거나_발급일이_지나면_확인_필요다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        insertPolicyDocument(policyId, documentId("주민등록등본"), "REQUIRED", "발급일로부터 3일 이내", 1);
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null, Map.of(), 4, null)));
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult(RESIDENT_COPY, 0.95));
        long reviewId = pendingReview(1L, policyId, null);

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.findings[0].result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.findings[1].message").value(
                        "등본 세대원 수(3명)와 입력한 가구원 수(4명)가 달라요. 정책마다 가구원 기준이 다를 수 있으니 확인해 주세요"))
                .andExpect(jsonPath("$.data.findings[2].result").value("NO_ISSUE_FOUND"));
    }

    @Test
    void 글자를_읽지_못하면_재촬영_요청이다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult("흐릿", 0.3));
        long reviewId = pendingReview(1L, policyId, null);

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.status").value("RETAKE_REQUIRED"))
                .andExpect(jsonPath("$.data.documentType").value(nullValue()))
                .andExpect(jsonPath("$.data.result").value(nullValue()));
    }

    @Test
    void 유형을_알_수_없으면_유형_선택을_요청한다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult("무엇인지 알 수 없는 문서입니다. 내용 없음.", 0.9));
        long reviewId = pendingReview(1L, policyId, null);

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.status").value("TYPE_SELECTION_REQUIRED"));
    }

    @Test
    void 민감정보_동의_없이_건강_정보_서류로_판별되면_바로_지운다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult("진 단 서\n병명: 생략\n발급일: 2026.12.01", 0.9));
        long reviewId = pendingReview(1L, policyId, null);

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        assertThat(reviewRepository.findById(reviewId)).isEmpty();
    }

    @Test
    void 다른_회원의_검토나_보관_기간이_지난_검토는_404다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        long reviewId = pendingReview(1L, policyId, null);
        jdbcClient.sql("""
                        INSERT INTO document_reviews (member_id, policy_id, status, masked, retention_days, created_at, expires_at)
                        VALUES (1, :policyId, 'DONE', TRUE, 1, :created, :expires)
                        """)
                .param("policyId", policyId)
                .param("created", NOW.minusDays(2))
                .param("expires", NOW.minusDays(1))
                .update();
        long expiredId = jdbcClient.sql("SELECT MAX(id) FROM document_reviews").query(Long.class).single();

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(2L)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", expiredId).with(member(1L)))
                .andExpect(status().isNotFound());
    }

    @Test
    void 삭제하면_204이고_다시_지우면_404다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        long reviewId = pendingReview(1L, policyId, null);

        mockMvc.perform(delete("/api/v1/me/document-reviews/{id}", reviewId).with(member(2L)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(status().isNotFound());
    }

    @Test
    void 보관_기간이_지난_검토는_자동_파기_대상이다() {
        long policyId = insertPolicy("청년 월세 지원");
        long reviewId = pendingReview(1L, policyId, null);
        jdbcClient.sql("UPDATE document_reviews SET expires_at = :expires WHERE id = :id")
                .param("expires", NOW).param("id", reviewId).update();

        assertThat(reviewRepository.deleteExpired(NOW)).isEqualTo(1);
    }

    private ResultActions submit(long memberId, byte[] content, long policyId, Long documentIdHint) throws Exception {
        return mockMvc.perform(request(memberId, content, policyId, documentIdHint));
    }

    private MockMultipartHttpServletRequestBuilder request(long memberId, byte[] content, long policyId, Long documentIdHint) {
        MockMultipartHttpServletRequestBuilder builder = multipart("/api/v1/me/document-reviews")
                .file(new MockMultipartFile("file", "doc.bin", "application/octet-stream", content));
        builder.param("policyId", String.valueOf(policyId));
        if (documentIdHint != null) {
            builder.param("documentIdHint", String.valueOf(documentIdHint));
        }
        builder.with(member(memberId));
        return builder;
    }

    @Test
    void 서류_업로드_동의를_철회하면_검토본을_바로_지운다() throws Exception {
        agree(1L, "TERMS", "PRIVACY_REQUIRED", "AGE_14_OR_OLDER", "DOCUMENT_UPLOAD");
        long policyId = insertPolicy("청년 월세 지원");
        jdbcClient.sql("""
                        INSERT INTO document_reviews (member_id, policy_id, status, masked, retention_days, created_at, expires_at)
                        VALUES (1, :policyId, 'DONE', TRUE, 30, :now, :expires)
                        """)
                .param("policyId", policyId)
                .param("now", NOW)
                .param("expires", NOW.plusDays(30))
                .update();

        mockMvc.perform(put("/api/v1/me/consents").with(member(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"consents": [{"type": "DOCUMENT_UPLOAD", "version": "2026-12-01", "agreed": false}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.effects.purgedFields", contains("documentReviews")));

        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM document_reviews WHERE member_id = 1").query(Long.class).single()).isZero();
    }

    // ---- 내 검토 목록 ----

    @Test
    void 올린_파일_이름은_경로를_떼고_주민등록번호를_가려_목록에_보여준다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        agree(1L, "DOCUMENT_UPLOAD");

        mockMvc.perform(multipart("/api/v1/me/document-reviews")
                        .file(new MockMultipartFile("file", "C:\\fakepath\\900101-1234567_주민등록등본.pdf",
                                "application/pdf", PDF))
                        .param("policyId", String.valueOf(policyId))
                        .with(member(1L)))
                .andExpect(status().isAccepted());

        list(1L, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].policyId").value(policyId))
                .andExpect(jsonPath("$.data.items[0].fileName").value("900101-1******_주민등록등본.pdf"))
                .andExpect(jsonPath("$.data.items[0].status").value("PROCESSING"))
                .andExpect(jsonPath("$.data.items[0].uploadedAt").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.items[0].expiresAt").value("2027-01-16T10:00:00+09:00"));
    }

    @Test
    void 내_검토_목록은_보관_기간이_남은_것만_최근_순으로_주고_정책으로_거른다() throws Exception {
        long rent = insertPolicy("청년 월세 지원");
        long scholarship = insertPolicy("국가장학금");
        long older = insertReview(1L, rent, NOW.minusDays(2), NOW.plusDays(28));
        long newer = insertReview(1L, scholarship, NOW.minusHours(1), NOW.plusDays(30));
        insertReview(1L, rent, NOW.minusDays(40), NOW.minusDays(10));
        insertReview(2L, rent, NOW, NOW.plusDays(30));

        list(1L, null)
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].reviewId").value(newer))
                .andExpect(jsonPath("$.data.items[0].fileName").value(nullValue()))
                .andExpect(jsonPath("$.data.items[1].reviewId").value(older))
                .andExpect(jsonPath("$.data.items[1].uploadedAt").value("2026-12-15T10:00:00+09:00"));
        list(1L, rent)
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].reviewId").value(older));
        mockMvc.perform(get("/api/v1/me/document-reviews")).andExpect(status().isUnauthorized());
    }

    private ResultActions list(long memberId, Long policyId) throws Exception {
        var builder = get("/api/v1/me/document-reviews").with(member(memberId));
        if (policyId != null) {
            builder.param("policyId", String.valueOf(policyId));
        }
        return mockMvc.perform(builder);
    }

    private long insertReview(long memberId, long policyId, LocalDateTime createdAt, LocalDateTime expiresAt) {
        jdbcClient.sql("""
                        INSERT INTO document_reviews (member_id, policy_id, status, masked, retention_days, created_at, expires_at)
                        VALUES (:memberId, :policyId, 'DONE', TRUE, 30, :created, :expires)
                        """)
                .param("memberId", memberId)
                .param("policyId", policyId)
                .param("created", createdAt)
                .param("expires", expiresAt)
                .update();
        return jdbcClient.sql("SELECT MAX(id) FROM document_reviews").query(Long.class).single();
    }

    private long pendingReview(long memberId, long policyId, Long hint) {
        jdbcClient.sql("""
                        INSERT INTO document_reviews (member_id, policy_id, document_id_hint, status, masked, retention_days,
                                                      created_at, expires_at)
                        VALUES (:memberId, :policyId, :hint, 'PROCESSING', FALSE, 30, :now, :expires)
                        """)
                .param("memberId", memberId)
                .param("policyId", policyId)
                .param("hint", hint)
                .param("now", NOW)
                .param("expires", NOW.plusDays(30))
                .update();
        return jdbcClient.sql("SELECT MAX(id) FROM document_reviews").query(Long.class).single();
    }

    private void insertPolicyDocument(long policyId, long documentId, String requirement, String validityText, int order) {
        jdbcClient.sql("""
                        INSERT INTO policy_documents (policy_id, document_id, requirement, gov_check, validity_text, source_text, sort_order)
                        VALUES (:policyId, :documentId, :requirement, FALSE, :validity, '원문', :order)
                        """)
                .param("policyId", policyId)
                .param("documentId", documentId)
                .param("requirement", requirement)
                .param("validity", validityText)
                .param("order", order)
                .update();
    }
}
