package com.example.benefit.code;

import com.example.benefit.code.dto.RegionCode;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 지역 코드 조회 (API-014).
 * 현재는 대표 시도 스텁. 실제 시군구 전체는 공통 코드 테이블 확정 후 연동한다.
 */
@Service
public class RegionCodeService {

    public List<RegionCode> getRegions() {
        return List.of(
                new RegionCode("11", "서울특별시", List.of(
                        new RegionCode("11110", "종로구", null),
                        new RegionCode("11680", "강남구", null)
                )),
                new RegionCode("26", "부산광역시", List.of(
                        new RegionCode("26110", "중구", null)
                )),
                new RegionCode("41", "경기도", List.of(
                        new RegionCode("41111", "수원시 장안구", null)
                ))
        );
    }
}
