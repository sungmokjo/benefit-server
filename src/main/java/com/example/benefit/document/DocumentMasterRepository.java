package com.example.benefit.document;

import java.util.Collection;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface DocumentMasterRepository extends Repository<DocumentMaster, Long> {

    List<DocumentMaster> findByIdIn(Collection<Long> ids);
}
