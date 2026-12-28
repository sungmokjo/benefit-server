package com.example.benefit.domain.document.repository;

import com.example.benefit.domain.document.entity.DocumentListOrigin;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 정책 서류 목록을 누가 만들었는지(policy_document_lists)와, 자동 채우기가 읽고 쓰는 SQL.
 * <ul>
 *   <li>운영자 저장과 자동 채우기는 policy_document_lists의 정책 행을 잠그고 나서 목록을 바꾼다. 그래서 겹쳐도 하나씩 차례로 처리한다.</li>
 *   <li>모든 정책을 채울 때 1분 안에 끝나도록 여러 정책을 문장 하나로 읽고 쓴다.</li>
 * </ul>
 */
@Repository
@RequiredArgsConstructor
public class PolicyDocumentListRepository {

    private static final String TEXT_COLUMNS = "SELECT id AS policy_id, documents_text, apply_method_text FROM policies ";

    private final JdbcClient jdbcClient;

    /** 목록을 만든 쪽. 목록을 만든 적이 없는 정책은 결과에 없다. */
    public Map<Long, DocumentListOrigin> findOrigins(Collection<Long> policyIds) {
        return jdbcClient.sql("SELECT policy_id, origin FROM policy_document_lists WHERE policy_id IN (:policyIds)")
                .param("policyIds", policyIds)
                .query((rs, rowNum) -> Map.entry(rs.getLong("policy_id"), DocumentListOrigin.valueOf(rs.getString("origin"))))
                .list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** 운영자 목록으로 표시하고, 호출한 트랜잭션이 끝날 때까지 잠근다. */
    public void markOperator(long policyId) {
        jdbcClient.sql("""
                        INSERT INTO policy_document_lists (policy_id, origin) VALUES (:policyId, 'OPERATOR')
                        ON DUPLICATE KEY UPDATE origin = 'OPERATOR'
                        """)
                .param("policyId", policyId)
                .update();
    }

    /**
     * 자동으로 바꿀 목록들을 호출한 트랜잭션이 끝날 때까지 잠근다.
     *
     * @return 잠근 정책 중 자동으로 바꿔도 되는 것. 그사이 운영자가 저장한 정책은 빠진다
     */
    public List<Long> lockForFill(Collection<Long> policyIds) {
        jdbcClient.sql("""
                        INSERT INTO policy_document_lists (policy_id, origin)
                        SELECT id, 'AUTO' FROM policies WHERE id IN (:policyIds) ORDER BY id
                        ON DUPLICATE KEY UPDATE origin = origin
                        """)
                .param("policyIds", policyIds)
                .update();
        return jdbcClient.sql("""
                        SELECT policy_id FROM policy_document_lists
                        WHERE policy_id IN (:policyIds) AND origin = 'AUTO' ORDER BY policy_id FOR UPDATE
                        """)
                .param("policyIds", policyIds)
                .query(Long.class)
                .list();
    }

    public List<DocumentsText> findTexts(Collection<Long> policyIds) {
        return jdbcClient.sql(TEXT_COLUMNS + "WHERE id IN (:policyIds)")
                .param("policyIds", policyIds)
                .query(DocumentsText.class)
                .list();
    }

    /** 이 ID 다음 정책들의 원문. ID 순서대로 limit개까지. */
    public List<DocumentsText> findTextsAfter(long policyId, int limit) {
        return jdbcClient.sql(TEXT_COLUMNS + "WHERE id > :policyId ORDER BY id LIMIT :limit")
                .param("policyId", policyId)
                .param("limit", limit)
                .query(DocumentsText.class)
                .list();
    }

    /** 정책별 목록(화면 순서). 목록이 빈 정책은 결과에 없다. */
    public Map<Long, List<DocumentRow>> findRows(Collection<Long> policyIds) {
        return jdbcClient.sql("""
                        SELECT policy_id, document_id, requirement, condition_text, gov_check, needs_agency_check,
                               validity_text, source_text, sort_order
                          FROM policy_documents WHERE policy_id IN (:policyIds) ORDER BY policy_id, sort_order
                        """)
                .param("policyIds", policyIds)
                .query(DocumentRow.class)
                .list().stream()
                .collect(Collectors.groupingBy(DocumentRow::policyId));
    }

    /** 정책들의 목록을 통째로 바꾼다. rows에 없는 정책은 목록이 빈다. */
    public void replaceRows(Collection<Long> policyIds, List<DocumentRow> rows) {
        jdbcClient.sql("DELETE FROM policy_documents WHERE policy_id IN (:policyIds)")
                .param("policyIds", policyIds)
                .update();
        if (rows.isEmpty()) {
            return;
        }
        List<Object> params = new ArrayList<>();
        for (DocumentRow row : rows) {
            Collections.addAll(params, row.policyId(), row.documentId(), row.requirement().name(), row.conditionText(), row.govCheck(),
                    row.needsAgencyCheck(), row.validityText(), row.sourceText(), row.sortOrder());
        }
        jdbcClient.sql("""
                        INSERT INTO policy_documents (policy_id, document_id, requirement, condition_text, gov_check,
                                                      needs_agency_check, validity_text, source_text, sort_order)
                        VALUES\s""" + String.join(", ", Collections.nCopies(rows.size(), "(?, ?, ?, ?, ?, ?, ?, ?, ?)")))
                .params(params)
                .update();
    }

    /**
     * 서류를 찾을 원문.
     *
     * @param documentsText   원천이 준 서류 문구. 없으면 null
     * @param applyMethodText 신청 방법 글. 서류 문구에 서류가 없으면 여기서 찾는다. 없으면 null
     */
    public record DocumentsText(long policyId, String documentsText, String applyMethodText) {
    }

    /** 자동으로 채우는 서류 한 줄. 자동 판정 규칙(condition_field 등)은 운영자만 넣으므로 없다. */
    public record DocumentRow(long policyId, long documentId, DocumentRequirement requirement, String conditionText,
                              boolean govCheck, boolean needsAgencyCheck, String validityText, String sourceText,
                              int sortOrder) {
    }
}
