package com.example.benefit.domain.banner.repository;

import com.example.benefit.domain.banner.entity.AdminBanner;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminBannerRepository extends JpaRepository<AdminBanner, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM AdminBanner b WHERE b.id = :id")
    Optional<AdminBanner> findForUpdate(@Param("id") Long id);
}
