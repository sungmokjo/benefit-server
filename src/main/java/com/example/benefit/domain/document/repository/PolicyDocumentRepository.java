package com.example.benefit.domain.document.repository;

import com.example.benefit.domain.document.entity.PolicyDocument;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface PolicyDocumentRepository extends JpaRepository<PolicyDocument, Long> {

    List<PolicyDocument> findByPolicyIdInOrderByPolicyIdAscSortOrderAsc(Collection<Long> policyIds);

    List<PolicyDocument> findByPolicyIdOrderBySortOrderAsc(Long policyId);

    Optional<PolicyDocument> findByPolicyIdAndDocumentId(Long policyId, Long documentId);

    boolean existsByPolicyId(Long policyId);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PolicyDocument d WHERE d.policyId = :policyId")
    void deleteByPolicyId(@Param("policyId") Long policyId);
}
