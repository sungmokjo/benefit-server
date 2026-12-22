package com.example.benefit.code;

import com.example.benefit.code.dto.RegionCode;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 지역 코드 조회 (API-014). 전국 17개 시·도(행정표준 법정동 코드 앞 2자리).
 * 시·군·구 목록은 추후 공통 코드 테이블로 연동한다(현재 children은 비움).
 */
@Service
public class RegionCodeService {

    private static final List<RegionCode> SIDO = List.of(
            new RegionCode("11", "서울특별시", null),
            new RegionCode("26", "부산광역시", null),
            new RegionCode("27", "대구광역시", null),
            new RegionCode("28", "인천광역시", null),
            new RegionCode("29", "광주광역시", null),
            new RegionCode("30", "대전광역시", null),
            new RegionCode("31", "울산광역시", null),
            new RegionCode("36", "세종특별자치시", null),
            new RegionCode("41", "경기도", null),
            new RegionCode("42", "강원특별자치도", null),
            new RegionCode("43", "충청북도", null),
            new RegionCode("44", "충청남도", null),
            new RegionCode("45", "전북특별자치도", null),
            new RegionCode("46", "전라남도", null),
            new RegionCode("47", "경상북도", null),
            new RegionCode("48", "경상남도", null),
            new RegionCode("50", "제주특별자치도", null)
    );

    public List<RegionCode> getRegions() {
        return SIDO;
    }
}
