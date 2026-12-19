package com.example.benefit.domain.comparison.repository;

import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 비교표에 필요한 정책 부가 정보(소득 기준·서류·신청 방법·중복 관계)를 한 번에 읽는다. */
@Repository
@RequiredArgsConstructor
public class ComparisonQueryRepository {

    private final JdbcClient jdbcClient;

    /** 사용자에게 보여도 되는(ACTIVE·RECHECK_REQUIRED) 관계 중 주어진 정책끼리의 것. */
    public List<PolicyRelation> findVisibleRelations(Collection<Long> policyIds) {
        return jdbcClient.sql("""
                        SELECT * FROM policy_relations
                        WHERE policy_a_id IN (:ids) AND policy_b_id IN (:ids)
                          AND relation_status IN ('ACTIVE', 'RECHECK_REQUIRED')
                        """)
                .param("ids", policyIds)
                .query(PolicyRelation.class)
                .list();
    }

    public List<IncomeCriterion> findIncomeCriteria(Collection<Long> policyIds) {
        return jdbcClient.sql("""
                        SELECT policy_id, criterion_text FROM policy_income_rules
                        WHERE policy_id IN (:ids) ORDER BY policy_id, sort_order, id
                        """)
                .param("ids", policyIds)
                .query(IncomeCriterion.class)
                .list();
    }

    public List<DocumentItem> findDocuments(Collection<Long> policyIds) {
        return jdbcClient.sql("""
                        SELECT pd.policy_id, dm.name, pd.requirement FROM policy_documents pd
                        JOIN document_masters dm ON dm.id = pd.document_id
                        WHERE pd.policy_id IN (:ids) ORDER BY pd.policy_id, pd.sort_order
                        """)
                .param("ids", policyIds)
                .query(DocumentItem.class)
                .list();
    }

    public List<ApplyMethod> findApplyMethods(Collection<Long> policyIds) {
        return jdbcClient.sql("""
                        SELECT policy_id, online_available, offline_available FROM policy_application_guides
                        WHERE policy_id IN (:ids)
                        """)
                .param("ids", policyIds)
                .query(ApplyMethod.class)
                .list();
    }

    public record IncomeCriterion(Long policyId, String criterionText) {
    }

    public record DocumentItem(Long policyId, String name, String requirement) {
    }

    public record ApplyMethod(Long policyId, Boolean onlineAvailable, Boolean offlineAvailable) {
    }
}
