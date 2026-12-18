package com.example.benefit.domain.document.repository;

import com.example.benefit.domain.document.entity.PolicyDocument;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

public interface PolicyDocumentRepository extends ListCrudRepository<PolicyDocument, Long> {

    List<PolicyDocument> findByPolicyIdInOrderByPolicyIdAscSortOrderAsc(Collection<Long> policyIds);

    Optional<PolicyDocument> findByPolicyIdAndDocumentId(Long policyId, Long documentId);

    @Modifying
    @Query("DELETE FROM policy_documents WHERE policy_id = :policyId")
    void deleteByPolicyId(@Param("policyId") Long policyId);
}
