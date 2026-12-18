package com.example.benefit.applicationguide;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface RegionalAgencyRepository extends Repository<RegionalAgency, Long> {

    Optional<RegionalAgency> findByAgencyTypeAndSigunguCode(String agencyType, String sigunguCode);
}
