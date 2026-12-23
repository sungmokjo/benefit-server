package com.example.benefit.domain.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.example.benefit.support.ApiTestSupport;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 서버가 켜질 때 비어 있던 정책 서류 목록을 채우는지 본다. */
class PolicyDocumentStartupFillTest extends ApiTestSupport {

    @Autowired
    private PolicyDocumentAdminService policyDocumentAdminService;

    @Test
    void 켜질_때_비어_있던_목록을_채우고_다시_켜도_그대로다() {
        long policyId = insertPolicy("청년 월세 지원");
        jdbcClient.sql("UPDATE policies SET documents_text = '통장사본, 재학증명서' WHERE id = ?").param(policyId).update();
        PolicyDocumentStartupFill startupFill = new PolicyDocumentStartupFill(policyDocumentAdminService);

        startupFill.onStartup();
        List<Long> filled = rowIds(policyId);
        startupFill.onStartup();

        assertThat(filled).hasSize(2);
        assertThat(rowIds(policyId)).isEqualTo(filled);
        assertThat(auditLogs("POLICY_DOCUMENTS", "ALL")).contains("SYSTEM_STARTUP POLICY_DOCUMENTS_FILLED");
    }

    @Test
    void 채우지_못해도_서버는_계속_켜진다() {
        PolicyDocumentAdminService failing = mock(PolicyDocumentAdminService.class);
        doThrow(new IllegalStateException("db down")).when(failing).fillDocuments(any());

        assertThatCode(() -> new PolicyDocumentStartupFill(failing).onStartup()).doesNotThrowAnyException();
    }

    private List<Long> rowIds(long policyId) {
        return jdbcClient.sql("SELECT id FROM policy_documents WHERE policy_id = ? ORDER BY id").param(policyId)
                .query(Long.class).list();
    }
}
