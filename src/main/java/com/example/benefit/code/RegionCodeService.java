package com.example.benefit.code;

import com.example.benefit.code.dto.RegionCode;
import com.example.benefit.domain.collection.service.PolicyRegions;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Stream;

/**
 * 지역 코드 조회 (API-014). 전국 16개 시·도(행정표준 법정동 코드 앞 2자리)와 그 안 시·군·구 전체.
 * 이름과 코드는 수집(DAT-01, policies.region_code)·자격 판정(ELG-01)과 같은 표({@link PolicyRegions})에서 가져온다 —
 * 목록 코드가 어긋나면 지역 필터에서 해당 정책이 빠진다.
 * <ul>
 *     <li>강원·전북은 특별자치도 전환 뒤 코드(51·52), 광주·전남은 전남광주통합특별시(12)다.</li>
 *     <li>구가 있는 시는 시와 구가 모두 있다('수원시', '수원시 장안구').</li>
 *     <li>세종은 시·군·구가 없어 children이 없다(프론트는 이때 '전체'를 시·도 코드로 저장한다).</li>
 * </ul>
 */
@Service
public class RegionCodeService {

    private static final List<RegionCode> SIDO = Stream.of("11", "26", "27", "28", "30", "31", "36", "41",
                    "51", "43", "44", "52", "12", "47", "48", "50")
            .map(RegionCodeService::sido)
            .toList();

    public List<RegionCode> getRegions() {
        return SIDO;
    }

    private static RegionCode sido(String code) {
        List<RegionCode> children = PolicyRegions.sigunguNames(code).entrySet().stream()
                .map(sigungu -> new RegionCode(sigungu.getKey(), sigungu.getValue(), null))
                .toList();
        return new RegionCode(code, PolicyRegions.sidoName(code), children.isEmpty() ? null : children);
    }
}
