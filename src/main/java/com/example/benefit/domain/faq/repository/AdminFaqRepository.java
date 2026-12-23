package com.example.benefit.domain.faq.repository;

import com.example.benefit.domain.faq.entity.AdminFaq;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminFaqRepository extends JpaRepository<AdminFaq, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM AdminFaq f WHERE f.id = :id")
    Optional<AdminFaq> findForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM AdminFaq f ORDER BY f.id")
    List<AdminFaq> findAllForUpdate();

    @Query("SELECT COALESCE(MAX(f.sortOrder), 0) FROM AdminFaq f")
    int findLastSortOrder();
}
