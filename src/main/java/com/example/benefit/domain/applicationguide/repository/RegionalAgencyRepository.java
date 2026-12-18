package com.example.benefit.domain.applicationguide.repository;

import com.example.benefit.domain.applicationguide.entity.RegionalAgency;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface RegionalAgencyRepository extends Repository<RegionalAgency, Long> {

    Optional<RegionalAgency> findByAgencyTypeAndSigunguCode(String agencyType, String sigunguCode);
}
