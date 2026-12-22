package com.example.benefit.domain.comparison.repository;

import com.example.benefit.domain.comparison.entity.PolicyRelation;
import com.example.benefit.domain.comparison.entity.RelationStatus;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * 비교표에 필요한 정책 부가 정보(소득 기준·서류·신청 방법·중복 관계)를 한 번에 읽는다.
 * 여러 기능의 엔티티를 가로질러 읽기만 하므로 Spring Data 리포지토리 대신 JPQL로 조회한다.
 */
@Repository
@RequiredArgsConstructor
public class ComparisonQueryRepository {

    /** 사용자에게 보여도 되는 관계 상태(검수 전 PENDING_REVIEW는 숨긴다). */
    public static final List<RelationStatus> VISIBLE_STATUSES = List.of(RelationStatus.ACTIVE, RelationStatus.RECHECK_REQUIRED);

    private final EntityManager entityManager;

    /** 주어진 정책끼리의 관계 중 사용자에게 보여도 되는 것. */
    public List<PolicyRelation> findVisibleRelations(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return List.of();
        }
        return entityManager.createQuery("""
                        SELECT r FROM PolicyRelation r
                         WHERE r.policyAId IN :ids AND r.policyBId IN :ids AND r.relationStatus IN :visible
                        """, PolicyRelation.class)
                .setParameter("ids", policyIds)
                .setParameter("visible", VISIBLE_STATUSES)
                .getResultList();
    }

    /** 주어진 정책이 한쪽에 들어간 관계 중 사용자에게 보여도 되는 것. 상대 정책은 주어진 정책 밖이어도 된다. */
    public List<PolicyRelation> findVisibleRelationsOf(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return List.of();
        }
        return entityManager.createQuery("""
                        SELECT r FROM PolicyRelation r
                         WHERE (r.policyAId IN :ids OR r.policyBId IN :ids) AND r.relationStatus IN :visible
                         ORDER BY r.id
                        """, PolicyRelation.class)
                .setParameter("ids", policyIds)
                .setParameter("visible", VISIBLE_STATUSES)
                .getResultList();
    }

    public List<IncomeCriterion> findIncomeCriteria(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return List.of();
        }
        return entityManager.createQuery("""
                        SELECT r.policyId, r.criterionText FROM PolicyIncomeRule r
                         WHERE r.policyId IN :ids ORDER BY r.policyId, r.sortOrder, r.id
                        """, IncomeCriterion.class)
                .setParameter("ids", policyIds)
                .getResultList();
    }

    public List<DocumentItem> findDocuments(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return List.of();
        }
        return entityManager.createQuery("""
                        SELECT d.policyId, m.name, d.requirement FROM PolicyDocument d
                          JOIN DocumentMaster m ON m.id = d.documentId
                         WHERE d.policyId IN :ids ORDER BY d.policyId, d.sortOrder
                        """, DocumentItem.class)
                .setParameter("ids", policyIds)
                .getResultList();
    }

    public List<ApplyMethod> findApplyMethods(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return List.of();
        }
        return entityManager.createQuery("""
                        SELECT g.policyId, g.onlineAvailable, g.offlineAvailable, g.applyUrl FROM ApplicationGuide g
                         WHERE g.policyId IN :ids
                        """, ApplyMethod.class)
                .setParameter("ids", policyIds)
                .getResultList();
    }

    public record IncomeCriterion(Long policyId, String criterionText) {
    }

    public record DocumentItem(Long policyId, String name, DocumentRequirement requirement) {
    }

    public record ApplyMethod(Long policyId, Boolean onlineAvailable, Boolean offlineAvailable, String applyUrl) {
    }
}
