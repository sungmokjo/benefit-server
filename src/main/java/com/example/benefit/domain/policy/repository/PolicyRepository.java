package com.example.benefit.domain.policy.repository;

import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface PolicyRepository extends Repository<Policy, Long> {

    Optional<Policy> findById(Long id);

    boolean existsById(Long id);

    List<Policy> findByIdIn(Collection<Long> ids);

    List<Policy> findAll();

    default Policy getById(Long id) {
        return findById(id).orElseThrow(() -> new ApiException(ErrorCode.POLICY_NOT_FOUND));
    }

    default void verifyExists(Long id) {
        if (!existsById(id)) {
            throw new ApiException(ErrorCode.POLICY_NOT_FOUND);
        }
    }
}
