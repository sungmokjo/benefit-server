package com.example.benefit.code;

import com.example.benefit.code.dto.RegionCode;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 지역 코드 조회 (API-014). 전국 시·도(행정표준 법정동 코드 앞 2자리)와 그 안 시·군·구(앞 5자리) 전체.
 * 코드표는 {@code classpath:codes/regions.csv}(2026-07-01 기준)에서 읽는다 — 행정구역이 바뀌면 그 파일만 고친다.
 * 2026-07-01 광주광역시(29)·전라남도(46)가 전남광주통합특별시(12)로 합쳐졌고, 인천 자치구 개편·화성시 일반구 신설이 반영돼 있다.
 * 강원·전북은 특별자치도 코드(51·52)다. 수집(DAT-01, policies.region_code)·판정(거주지 조건)도 같은 코드를 쓴다(PolicyRegions).
 * 프론트는 시·군·구를 이름으로 찾으므로 일반구는 "수원시 장안구"처럼 시와 구 사이를 띄운다.
 */
@Service
public class RegionCodeService {

    static final String RESOURCE = "codes/regions.csv";

    private final List<RegionCode> regions;

    public RegionCodeService() {
        this.regions = load();
    }

    public List<RegionCode> getRegions() {
        return regions;
    }

    private static List<RegionCode> load() {
        Map<String, String> sidoNames = new LinkedHashMap<>();
        Map<String, List<RegionCode>> children = new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource(RESOURCE).getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean header = true;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                if (header) {
                    header = false;
                    continue;
                }
                String[] cols = line.split(",", -1);
                if (cols.length != 4) {
                    throw new IllegalStateException("지역 코드 파일 형식 오류: " + line);
                }
                sidoNames.putIfAbsent(cols[0].strip(), cols[1].strip());
                children.computeIfAbsent(cols[0].strip(), k -> new ArrayList<>())
                        .add(new RegionCode(cols[2].strip(), cols[3].strip(), null));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("지역 코드 파일을 읽지 못했어요: " + RESOURCE, e);
        }
        List<RegionCode> out = new ArrayList<>();
        sidoNames.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(sido -> out.add(new RegionCode(sido.getKey(), sido.getValue(),
                        List.copyOf(children.get(sido.getKey())))));
        return List.copyOf(out);
    }
}
