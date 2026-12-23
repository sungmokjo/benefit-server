package com.example.benefit.code;

import com.example.benefit.code.dto.RegionCode;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 지역 코드 조회 (API-014). 전국 17개 시·도(행정표준 법정동 코드 앞 2자리)와 그 안 시·군·구.
 * 강원·전북은 특별자치도 전환 뒤 코드(강원 51, 전북 52)를 쓴다 — 수집(DAT-01, policies.region_code)도
 * 같은 코드로 저장하므로 목록 코드가 어긋나면 지역 필터에서 해당 정책이 빠진다.
 * 시·군·구는 당장 쓰는 대표 구만 두고, 전체 목록은 추후 공통 코드 테이블로 연동한다.
 */
@Service
public class RegionCodeService {

    private static final List<RegionCode> SIDO = List.of(
            new RegionCode("11", "서울특별시", List.of(
                    new RegionCode("11110", "종로구", null),
                    new RegionCode("11680", "강남구", null)
            )),
            new RegionCode("26", "부산광역시", List.of(
                    new RegionCode("26110", "중구", null)
            )),
            new RegionCode("27", "대구광역시", null),
            new RegionCode("28", "인천광역시", null),
            new RegionCode("29", "광주광역시", null),
            new RegionCode("30", "대전광역시", null),
            new RegionCode("31", "울산광역시", null),
            new RegionCode("36", "세종특별자치시", null),
            new RegionCode("41", "경기도", List.of(
                    new RegionCode("41111", "수원시 장안구", null)
            )),
            new RegionCode("51", "강원특별자치도", null),
            new RegionCode("43", "충청북도", null),
            new RegionCode("44", "충청남도", null),
            new RegionCode("52", "전북특별자치도", null),
            new RegionCode("46", "전라남도", null),
            new RegionCode("47", "경상북도", null),
            new RegionCode("48", "경상남도", null),
            new RegionCode("50", "제주특별자치도", null)
    );

    public List<RegionCode> getRegions() {
        return SIDO;
    }
}
