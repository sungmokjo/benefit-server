package com.example.benefit.domain.document.repository;

import com.example.benefit.domain.document.entity.DocumentMaster;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface DocumentMasterRepository extends Repository<DocumentMaster, Long> {

    Optional<DocumentMaster> findById(Long id);

    List<DocumentMaster> findByIdIn(Collection<Long> ids);

    List<DocumentMaster> findAllByOrderByIdAsc();
}
