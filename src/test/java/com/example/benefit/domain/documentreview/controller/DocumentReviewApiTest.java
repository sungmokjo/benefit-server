package com.example.benefit.domain.documentreview.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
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
                .andExpect(jsonPath("$.data.result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.note").value("발급일 2026.12.10 · 가구원 3명이 입력 정보와 같아요"))
                .andExpect(jsonPath("$.data.findings", hasSize(2)))
                .andExpect(jsonPath("$.data.findings[0].check").value("ISSUE_DATE"))
                .andExpect(jsonPath("$.data.findings[0].result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.findings[1].check").value("HOUSEHOLD_SIZE"))
                .andExpect(jsonPath("$.data.findings[1].result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.expiresAt").value("2027-01-16T10:00:00+09:00"));

        // 아직 올리지 않은 필수 서류는 올린 서류의 결과에 섞지 않고 목록의 누락 행으로 준다
        list(1L, policyId)
                .andExpect(jsonPath("$.data.policyId").value(policyId))
                .andExpect(jsonPath("$.data.policyName").value("청년 월세 지원"))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.missingDocuments", hasSize(1)))
                .andExpect(jsonPath("$.data.missingDocuments[0].name").value("통장 사본"))
                .andExpect(jsonPath("$.data.missingDocuments[0].result").value("MISSING"))
                .andExpect(jsonPath("$.data.missingDocuments[0].note").value("이 정책의 필수 서류예요 · 거래 은행 발급"));

        String maskedText = reviewRepository.findById(reviewId).orElseThrow().getMaskedText();
        assertThat(maskedText).contains("홍길동", "900101-1******").doesNotContain("1234567");
        assertThat(jdbcClient.sql("SELECT masked_text FROM document_reviews WHERE id = :id").param("id", reviewId)
                .query(String.class).single()).as("DB에는 암호화해 둔다").startsWith("enc:").doesNotContain("홍길동");
    }

    @Test
    void 검토하는_동안_업로드_동의를_철회하면_결과를_남기지_않는다() {
        long policyId = insertPolicy("청년 월세 지원");
        long reviewId = pendingReview(1L, policyId, null);
        given(ocrEngine.read(any(), any())).willAnswer(invocation -> {
            jdbcClient.sql("""
                            INSERT INTO consents (member_id, consent_type, version, agreed, created_at)
                            VALUES (1, 'DOCUMENT_UPLOAD', DATE '2026-12-01', FALSE, :now)
                            """)
                    .param("now", NOW).update();
            return new OcrResult(RESIDENT_COPY, 0.95);
        });

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        assertThat(reviewRepository.findById(reviewId)).isEmpty();
    }

    @Test
    void 검토하다_오류가_나면_검토_중에_멈추지_않고_다시_올려_달라고_한다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        long reviewId = pendingReview(1L, policyId, null);
        given(ocrEngine.read(any(), any())).willThrow(new IllegalStateException("예상하지 못한 오류"));

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.status").value("RETAKE_REQUIRED"));
    }

    @Test
    void 검토_중인_서류가_많으면_잠시_뒤_다시_올리게_한다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        agree(1L, "DOCUMENT_UPLOAD");
        agree(2L, "DOCUMENT_UPLOAD");
        for (int i = 0; i < 5; i++) {
            pendingReview(1L, insertPolicy("다른 정책 " + i), null);
        }
        submit(1L, PNG, policyId, null)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
        submit(2L, PNG, policyId, null).andExpect(status().isAccepted());

        for (int i = 0; i < 14; i++) {
            pendingReview(100L + i, policyId, null);
        }
        submit(2L, PNG, policyId, null)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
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
                .andExpect(jsonPath("$.data.findings[0].message").value(
                        "발급일이 3일을 넘었어요(2026.12.10). 공고의 유효기간을 확인하세요."))
                .andExpect(jsonPath("$.data.findings[1].message").value(
                        "등본 세대원 수(3명)와 입력한 가구원 수(4명)가 달라요. 정책마다 가구원 기준이 다를 수 있으니 확인해 주세요."))
                .andExpect(jsonPath("$.data.findings", hasSize(2)))
                .andExpect(jsonPath("$.data.note", containsString(" · 등본 세대원 수(3명)와 입력한 가구원 수(4명)가 달라요")));
    }

    @Test
    void 같은_정책에_올린_다른_서류와_성명이_다르면_확인_필요다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult(RESIDENT_COPY, 0.95),
                new OcrResult("재학증명서\n성 명 : 홍 철 수\n위와 같이 재학하고 있음을 증명합니다.", 0.95),
                new OcrResult("성적증명서\n성명 이몽룡", 0.95));
        long residentCopy = pendingReview(1L, policyId, null);
        processor.process(residentCopy, PNG, DocumentFileType.PNG);

        long sameFamily = pendingReview(1L, policyId, null);
        processor.process(sameFamily, PNG, DocumentFileType.PNG);
        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", sameFamily).with(member(1L)))
                .andExpect(jsonPath("$.data.documentType.name").value("재학증명서"))
                .andExpect(jsonPath("$.data.findings[0].check").value("NAME_MATCH"))
                .andExpect(jsonPath("$.data.findings[0].result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.findings[0].message").value("다른 서류와 성명이 같아요"));

        long another = pendingReview(1L, policyId, null);
        processor.process(another, PNG, DocumentFileType.PNG);
        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", another).with(member(1L)))
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.findings[0].message").value(
                        "다른 서류와 성명이 달라요. 신청인 본인의 서류인지 확인해 주세요."));
    }

    @Test
    void 글자를_읽지_못하면_재촬영_요청이다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        given(ocrEngine.available()).willReturn(true);
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult("흐릿", 0.3));
        long reviewId = pendingReview(1L, policyId, null);

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.status").value("RETAKE_REQUIRED"))
                .andExpect(jsonPath("$.data.documentType").value(nullValue()))
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.note").value("글자를 읽지 못했어요. 밝은 곳에서 서류 전체가 보이게 다시 찍어 올려 주세요."));

        // 글자 인식 프로그램이 없는 서버면 다시 찍어도 읽을 수 없다
        given(ocrEngine.available()).willReturn(false);
        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.note").value("지금은 사진 속 글자를 읽을 수 없어요. 발급받은 PDF 파일로 올려 주세요."));
    }

    @Test
    void 유형을_알_수_없으면_유형_선택을_요청한다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        insertPolicyDocument(policyId, documentId("주민등록등본"), "REQUIRED", null, 1);
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult("무엇인지 알 수 없는 문서입니다. 내용 없음.", 0.9));
        long reviewId = pendingReview(1L, policyId, null);

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.status").value("TYPE_SELECTION_REQUIRED"))
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.note").value("어떤 서류인지 알아보지 못했어요. 서류 종류를 골라 다시 올려 주세요."));
    }

    @Test
    void 그_밖의_서류는_알아맞히지_않고_회원이_고를_때만_쓰며_건강_정보_서류로_다룬다() throws Exception {
        long policyId = insertPolicy("임산부 교통비 지원");
        long others = documentId("그 밖의 서류");
        insertPolicyDocument(policyId, others, "CONDITIONAL", null, 1);
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult("그 밖의 서류 안내. 임신확인서 1부", 0.9));
        long unknown = pendingReview(1L, policyId, null);

        processor.process(unknown, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", unknown).with(member(1L)))
                .andExpect(jsonPath("$.data.status").value("TYPE_SELECTION_REQUIRED"));
        agree(2L, "DOCUMENT_UPLOAD");
        submit(2L, PNG, policyId, others)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SENSITIVE_CONSENT_REQUIRED"));

        agree(1L, "SENSITIVE");
        long picked = pendingReview(1L, policyId, others);
        processor.process(picked, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", picked).with(member(1L)))
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.documentType.name").value("그 밖의 서류"))
                .andExpect(jsonPath("$.data.findings", hasSize(0)));
    }

    @Test
    void 목록에_없는_서류라도_원문에_서류가_더_적혀_있으면_없는_서류라고_하지_않는다() throws Exception {
        long complete = insertPolicy("서류를 모두 정리한 정책");
        insertPolicyDocument(complete, documentId("통장 사본"), "REQUIRED", null, 1);
        long withOthers = insertPolicy("원문에 서류가 더 있는 정책");
        insertPolicyDocument(withOthers, documentId("통장 사본"), "REQUIRED", null, 1);
        insertPolicyDocument(withOthers, documentId("그 밖의 서류"), "CONDITIONAL", null, 2);
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult("졸업증명서", 0.9));
        long notListed = pendingReview(1L, complete, null);
        long mayBeListed = pendingReview(1L, withOthers, null);

        processor.process(notListed, PNG, DocumentFileType.PNG);
        processor.process(mayBeListed, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", notListed).with(member(1L)))
                .andExpect(jsonPath("$.data.findings[*].message", hasItem("이 정책의 서류 목록에 없는 서류예요")));
        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", mayBeListed).with(member(1L)))
                .andExpect(jsonPath("$.data.documentType.name").value("졸업증명서"))
                .andExpect(jsonPath("$.data.findings", hasSize(0)));
    }

    @Test
    void 고를_서류_목록이_없는_정책이면_유형을_몰라도_검토를_끝내고_글은_남기지_않는다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult("성명: 홍길동\n무엇인지 알 수 없는 문서입니다.", 0.9));
        long reviewId = pendingReview(1L, policyId, null);

        processor.process(reviewId, PNG, DocumentFileType.PNG);

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.documentType").value(nullValue()))
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.findings", hasSize(1)))
                .andExpect(jsonPath("$.data.findings[0].check").value("MISSING_FROM_CHECKLIST"))
                .andExpect(jsonPath("$.data.findings[0].message").value(
                        "어떤 서류인지 알아보지 못했어요. 이 정책에 내는 서류가 맞는지 공고에서 확인해 주세요."));
        assertThat(reviewRepository.findById(reviewId).orElseThrow().getMaskedText()).isNull();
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
        agree(1L, "TERMS", "PRIVACY_REQUIRED", "DOCUMENT_UPLOAD");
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

    // ---- 공고에 유효기간이 없거나 정해 둔 서류가 아닐 때 ----

    @Test
    void 공고에_유효기간이_없어도_발급일을_보여주고_3개월이_넘었으면_확인하라고_한다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        insertPolicyDocument(policyId, documentId("주민등록초본"), "REQUIRED", null, 1);

        review(policyId, "주민등록표 (초본)\n성명 홍길동\n2026년 12월 10일\n마포구청장")
                .andExpect(jsonPath("$.data.result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.findings", hasSize(1)))
                .andExpect(jsonPath("$.data.findings[0].check").value("ISSUE_DATE"))
                .andExpect(jsonPath("$.data.note").value("발급일 2026.12.10 · 이 서류의 유효기간은 공고에서 찾지 못했어요"));
        review(policyId, "주민등록표 (초본)\n성명 홍길동\n2026년 9월 16일\n마포구청장")
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.note").value(
                        "발급한 지 3개월이 넘었어요(2026.9.16). 유효기간을 공고에서 찾지 못했으니 담당 기관에 확인해 주세요."));
        review(policyId, "주민등록표 (초본)\n성명 홍길동\n2026년 9월 17일\n마포구청장")
                .andExpect(jsonPath("$.data.result").value("NO_ISSUE_FOUND"));
        review(policyId, "주민등록표 (초본)\n발급일 2026.12.18")
                .andExpect(jsonPath("$.data.note").value("발급일이 오늘보다 뒤예요(2026.12.18). 다시 확인해 주세요."));
    }

    @Test
    void 공고의_기준이_기간이_아니면_발급일과_그_기준을_함께_보여준다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        insertPolicyDocument(policyId, documentId("주민등록초본"), "REQUIRED", "공고일 이후 발급분", 1);

        review(policyId, "주민등록표 (초본)\n발급일 2026.12.10")
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.note").value("발급일 2026.12.10. 공고의 기준(공고일 이후 발급분)에 맞는지 확인해 주세요."));
    }

    @Test
    void 유효기간이_없으면_다른_글과_함께_적힌_날짜를_발급일로_보지_않는다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");

        review(policyId, "가족관계증명서\n본인 홍길동 1990년 1월 1일")
                .andExpect(jsonPath("$.data.findings", hasSize(0)));
        review(policyId, "주택임대차표준계약서\n2024년 1월 1일")
                .andExpect(jsonPath("$.data.findings", hasSize(0)));
    }

    @Test
    void 종류만_알아낸_서류는_이상_없음이라고_하지_않는다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        insertPolicyDocument(policyId, documentId("통장 사본"), "REQUIRED", null, 1);

        review(policyId, "통장 사본\n예금주 홍길동")
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.documentType.name").value("통장 사본"))
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.findings", hasSize(0)))
                .andExpect(jsonPath("$.data.note").value("서류 종류만 확인했어요. 내용이 맞는지는 공고를 보고 직접 확인해 주세요."));
    }

    @Test
    void 공고의_그_밖의_서류에_적힌_이름이면_민감정보_동의_없이도_알아보고_글은_남기지_않는다() throws Exception {
        long policyId = insertPolicy("소상공인 지원");
        insertOthers(policyId, "지원신청서, 사업계획서, 사업자등록증, 재직증명서");

        review(policyId, "사업자등록증\n(일반과세자)\n성명 홍길동")
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.documentType").value(nullValue()))
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.findings", hasSize(1)))
                .andExpect(jsonPath("$.data.note").value("공고에 적힌 서류예요: 사업자등록증. 내용이 맞는지는 직접 확인해 주세요."));
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM document_reviews WHERE masked_text IS NOT NULL").query(Long.class).single()).isZero();
        review(policyId, "재직증명서\n성명 홍길동\n2026년 12월 10일\n길동상회")
                .andExpect(jsonPath("$.data.findings[0].message").value("발급일 2026.12.10 · 이 서류의 유효기간은 공고에서 찾지 못했어요"))
                .andExpect(jsonPath("$.data.findings[1].message").value("공고에 적힌 서류예요: 재직증명서. 내용이 맞는지는 직접 확인해 주세요."));
    }

    @Test
    void 공고에_적힌_건강_서류는_민감정보_동의가_있을_때만_이름을_남긴다() throws Exception {
        long policyId = insertPolicy("임산부 교통비 지원");
        insertOthers(policyId, "임신확인서 또는 산모수첩 (임산부 등록 시)");

        review(policyId, "임신확인서\n성명 홍길동")
                .andExpect(jsonPath("$.data.status").value("TYPE_SELECTION_REQUIRED"))
                .andExpect(jsonPath("$.data.findings", hasSize(0)));
        agree(1L, "SENSITIVE");
        review(policyId, "임신확인서\n성명 홍길동")
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.documentType.name").value("그 밖의 서류"))
                .andExpect(jsonPath("$.data.findings[0].message").value("공고에 적힌 서류예요: 임신확인서. 내용이 맞는지는 직접 확인해 주세요."));
    }

    @Test
    void 대신_낸_서류면_받아_주는지_확인하라고_하고_공고가_받는다고_적었으면_말하지_않는다() throws Exception {
        long graduatesOnly = insertPolicy("졸업생 지원");
        insertPolicyDocument(graduatesOnly, documentId("졸업증명서"), "REQUIRED", null, 1);
        long both = insertPolicy("졸업(예정)자 지원");
        insertPolicyDocument(both, documentId("졸업증명서"), "REQUIRED", null, 1);
        jdbcClient.sql("UPDATE policy_documents SET source_text = '졸업(예정)증명서 1부' WHERE policy_id = :id").param("id", both).update();
        String document = "졸업예정증명서\n성명 홍길동\n발급일 2026.12.10";

        review(graduatesOnly, document)
                .andExpect(jsonPath("$.data.result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.note").value("졸업예정증명서예요. 졸업증명서 대신 받아 주는지 공고나 담당 기관에서 확인해 주세요."));
        review(both, document)
                .andExpect(jsonPath("$.data.result").value("NO_ISSUE_FOUND"));
    }

    private ResultActions review(long policyId, String text) throws Exception {
        given(ocrEngine.read(any(), any())).willReturn(new OcrResult(text, 0.95));
        long reviewId = pendingReview(1L, policyId, null);
        processor.process(reviewId, PNG, DocumentFileType.PNG);
        return mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)));
    }

    private void insertOthers(long policyId, String sourceText) {
        insertPolicyDocument(policyId, documentId("그 밖의 서류"), "REQUIRED", null, 1);
        jdbcClient.sql("UPDATE policy_documents SET source_text = :text WHERE policy_id = :id")
                .param("text", sourceText).param("id", policyId).update();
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
                .andExpect(jsonPath("$.data.items[0].result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.items[0].note").value("검토 중이에요. 잠시 뒤 결과가 표시돼요."))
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
                .andExpect(jsonPath("$.data.policyName").value(nullValue()))
                .andExpect(jsonPath("$.data.missingDocuments", hasSize(0)))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].reviewId").value(newer))
                .andExpect(jsonPath("$.data.items[0].fileName").value(nullValue()))
                .andExpect(jsonPath("$.data.items[1].reviewId").value(older))
                .andExpect(jsonPath("$.data.items[1].uploadedAt").value("2026-12-15T10:00:00+09:00"));
        list(1L, rent)
                .andExpect(jsonPath("$.data.policyName").value("청년 월세 지원"))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].reviewId").value(older))
                .andExpect(jsonPath("$.data.items[0].result").value("NEEDS_CHECK"))
                .andExpect(jsonPath("$.data.items[0].note").value("서류 종류만 확인했어요. 내용이 맞는지는 공고를 보고 직접 확인해 주세요."));
        list(1L, 999_999L).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/me/document-reviews")).andExpect(status().isUnauthorized());
    }

    @Test
    void 올렸거나_고른_유형의_필수_서류는_누락으로_보지_않는다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        insertPolicyDocument(policyId, documentId("주민등록등본"), "REQUIRED", null, 1);
        insertPolicyDocument(policyId, documentId("통장 사본"), "REQUIRED", null, 2);
        insertPolicyDocument(policyId, documentId("임대차계약서 사본"), "OPTIONAL", null, 3);
        pendingReview(1L, policyId, documentId("통장 사본"));

        list(1L, policyId)
                .andExpect(jsonPath("$.data.missingDocuments", hasSize(1)))
                .andExpect(jsonPath("$.data.missingDocuments[0].name").value("주민등록등본"))
                .andExpect(jsonPath("$.data.missingDocuments[0].note").value("이 정책의 필수 서류예요 · 정부24 발급"));
    }

    @Test
    void 내게_해당하거나_해당하는지_모르는_조건부_서류도_누락으로_보고_해당_안_되는_것은_뺀다() throws Exception {
        long policyId = insertPolicy("국가장학금");
        mockMvc.perform(put("/api/v1/admin/policies/{policyId}/documents", policyId)
                        .with(editor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documents": [
                                  {"documentId": %d, "requirement": "REQUIRED", "govCheck": false, "sourceText": "주민등록등본"},
                                  {"documentId": %d, "requirement": "CONDITIONAL", "conditionText": "부모와 주민등록이 분리된 경우",
                                   "conditionRule": {"field": "separateHousehold", "operator": "EQ", "value": true},
                                   "govCheck": false, "sourceText": "가족관계증명서(해당자에 한함)"},
                                  {"documentId": %d, "requirement": "CONDITIONAL", "conditionText": "신입생·편입생이 아닌 경우",
                                   "conditionRule": {"field": "grade", "operator": "NE", "value": 1},
                                   "govCheck": false, "sourceText": "성적증명서(신입생·편입생 제외)"}
                                ]}
                                """.formatted(documentId("주민등록등본"), documentId("가족관계증명서"), documentId("성적증명서"))))
                .andExpect(status().isOk());
        given(memberProfileReader.read(1L))
                .willReturn(Optional.of(new MemberProfile(null, Map.of("separateHousehold", false))));
        pendingReview(1L, policyId, documentId("주민등록등본"));

        list(1L, policyId)
                .andExpect(jsonPath("$.data.missingDocuments", hasSize(1)))
                .andExpect(jsonPath("$.data.missingDocuments[0].name").value("성적증명서"))
                .andExpect(jsonPath("$.data.missingDocuments[0].result").value("MISSING"))
                .andExpect(jsonPath("$.data.missingDocuments[0].note")
                        .value("조건에 따라 필요할 수 있어요 · 신입생·편입생이 아닌 경우 · 재학 중인 학교 발급"));
    }

    @Test
    void 민감정보_동의가_없으면_입력해_둔_장애_여부로_서류를_빼지_않는다() throws Exception {
        long policyId = insertPolicy("장애인 활동 지원");
        mockMvc.perform(put("/api/v1/admin/policies/{policyId}/documents", policyId)
                        .with(editor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documents": [
                                  {"documentId": %d, "requirement": "CONDITIONAL", "conditionText": "등록 장애인인 경우",
                                   "conditionRule": {"field": "disability", "operator": "EQ", "value": true},
                                   "govCheck": false, "sourceText": "장애인증명서(해당자에 한함)"}
                                ]}
                                """.formatted(documentId("진단서"))))
                .andExpect(status().isOk());
        given(memberProfileReader.read(1L)).willReturn(Optional.of(new MemberProfile(null, Map.of("disability", false))));

        list(1L, policyId).andExpect(jsonPath("$.data.missingDocuments", hasSize(1)));
        agree(1L, "SENSITIVE");
        list(1L, policyId).andExpect(jsonPath("$.data.missingDocuments", hasSize(0)));
    }

    @Test
    void 담당_공무원이_확인하는_서류는_누락으로_보지_않고_본인_보관_서류에는_발급을_붙이지_않는다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        mockMvc.perform(put("/api/v1/admin/policies/{policyId}/documents", policyId)
                        .with(editor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documents": [
                                  {"documentId": %d, "requirement": "REQUIRED", "govCheck": true, "sourceText": "주민등록등본(행정정보 공동이용)"},
                                  {"documentId": %d, "requirement": "REQUIRED", "govCheck": false, "sourceText": "임대차계약서 사본"}
                                ]}
                                """.formatted(documentId("주민등록등본"), documentId("임대차계약서 사본"))))
                .andExpect(status().isOk());

        list(1L, policyId)
                .andExpect(jsonPath("$.data.missingDocuments", hasSize(1)))
                .andExpect(jsonPath("$.data.missingDocuments[0].name").value("임대차계약서 사본"))
                .andExpect(jsonPath("$.data.missingDocuments[0].note").value("이 정책의 필수 서류예요 · 본인 보관"));
    }

    @Test
    void 예전_검토에_섞인_다른_서류_누락_항목은_빼고_결과를_다시_계산한다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        long reviewId = insertReview(1L, policyId, NOW.minusDays(1), NOW.plusDays(29));
        jdbcClient.sql("UPDATE document_reviews SET review_result = 'MISSING' WHERE id = :id").param("id", reviewId).update();
        insertFinding(reviewId, 0, "ISSUE_DATE", "NO_ISSUE_FOUND", "발급일이 원문 유효기간(발급일로부터 3개월 이내) 안에 있어요");
        insertFinding(reviewId, 1, "MISSING_FROM_CHECKLIST", "MISSING", "아직 준비하지 않은 필수 서류가 있어요: 통장 사본");

        mockMvc.perform(get("/api/v1/me/document-reviews/{id}", reviewId).with(member(1L)))
                .andExpect(jsonPath("$.data.result").value("NO_ISSUE_FOUND"))
                .andExpect(jsonPath("$.data.findings", hasSize(1)))
                .andExpect(jsonPath("$.data.note").value("발급일이 원문 유효기간(발급일로부터 3개월 이내) 안에 있어요"));
    }

    @Test
    void 한_정책에_보관_중인_서류가_5개면_더_올릴_수_없다() throws Exception {
        long policyId = insertPolicy("청년 월세 지원");
        agree(1L, "DOCUMENT_UPLOAD");
        for (int i = 0; i < 4; i++) {
            insertReview(1L, policyId, NOW.minusHours(i + 1), NOW.plusDays(29));
        }
        insertReview(1L, policyId, NOW.minusDays(40), NOW.minusDays(10));

        submit(1L, PNG, policyId, null).andExpect(status().isAccepted());
        submit(1L, PNG, policyId, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REVIEW_FILE_LIMIT_EXCEEDED"));
    }

    private void insertFinding(long reviewId, int order, String check, String result, String message) {
        jdbcClient.sql("""
                        INSERT INTO document_review_findings (review_id, finding_order, check_type, review_result, message)
                        VALUES (:reviewId, :order, :check, :result, :message)
                        """)
                .param("reviewId", reviewId)
                .param("order", order)
                .param("check", check)
                .param("result", result)
                .param("message", message)
                .update();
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

    /** 동의하고 올려 검토를 기다리는 서류. */
    private long pendingReview(long memberId, long policyId, Long hint) {
        agree(memberId, "DOCUMENT_UPLOAD");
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
