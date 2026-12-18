package com.example.benefit.domain.document.repository;

import com.example.benefit.domain.document.entity.DocumentMaster;
import java.util.Collection;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface DocumentMasterRepository extends Repository<DocumentMaster, Long> {

    List<DocumentMaster> findByIdIn(Collection<Long> ids);
}
