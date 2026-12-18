package com.example.benefit.domain.policy.repository;

import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.global.error.BusinessException;
import com.example.benefit.global.error.ErrorCode;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface PolicyRepository extends Repository<Policy, Long> {

    Optional<Policy> findById(Long id);

    boolean existsById(Long id);

    List<Policy> findByIdIn(Collection<Long> ids);

    default Policy getById(Long id) {
        return findById(id).orElseThrow(() -> new BusinessException(ErrorCode.POLICY_NOT_FOUND));
    }

    default void verifyExists(Long id) {
        if (!existsById(id)) {
            throw new BusinessException(ErrorCode.POLICY_NOT_FOUND);
        }
    }
}
