package com.example.benefit.domain.collection.service;

import com.example.benefit.domain.policy.entity.RegionScope;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 정책의 대상 지역(DAT-01). 원천이 주는 지역 정보를 법정동 코드 앞자리(시도 2자리, 시군구 5자리)와 화면 이름으로 바꾼다.
 * 회원 거주지와 판정 규칙이 쓰는 코드와 같아서 '정책 코드로 시작하는 곳에 사는 사람이 대상'으로 비교한다.
 * <ul>
 *     <li>시도는 이름(정식·옛 이름·줄임)과 코드를 모두 안다. 강원·전북은 옛 코드(42·45)·옛 이름도 지금 코드(51·52)로 바꾼다.</li>
 *     <li>시군구 코드는 원천이 코드를 줄 때만(온통청년) 쓴다. 이름만 주는 원천(복지로 지자체, 정부24)은 시도 코드에 시군구 이름을 붙인다.
 *     시군구 이름을 코드로 바꿀 공통 지역 코드표(API-014)가 아직 없어서다.</li>
 * </ul>
 * 목록 규약: null이면 모름, 빈 목록이면 전국, 아니면 그 지역들.
 */
public final class PolicyRegions {

    /** 대상 지역 하나. code는 법정동 코드 앞자리, name은 화면 이름('서울특별시', '서울특별시 마포구') */
    public record Region(String code, String name) {
    }

    /** 전국 */
    public static final List<Region> NATIONWIDE = List.of();

    /** 온통청년 지역 코드가 이만큼의 시도에 걸치면 전국으로 본다(17개 시도 중 한두 곳이 빠진 목록도 전국이다) */
    static final int NATIONWIDE_SIDO_COUNT = 15;

    private static final Map<String, String> SIDO_NAMES = new LinkedHashMap<>();
    private static final Map<String, String> SIDO_CODES = new HashMap<>();
    private static final Map<String, String> LEGACY_CODES = Map.of("42", "51", "45", "52");
    private static final Pattern SIGUNGU = Pattern.compile(".+[시군구]");
    private static final Pattern CODE = Pattern.compile("\\d{5}");

    static {
        sido("11", "서울특별시", "서울", "서울시");
        sido("26", "부산광역시", "부산", "부산시");
        sido("27", "대구광역시", "대구", "대구시");
        sido("28", "인천광역시", "인천", "인천시");
        sido("29", "광주광역시", "광주");
        sido("30", "대전광역시", "대전", "대전시");
        sido("31", "울산광역시", "울산", "울산시");
        sido("36", "세종특별자치시", "세종", "세종시");
        sido("41", "경기도", "경기");
        sido("43", "충청북도", "충북");
        sido("44", "충청남도", "충남");
        sido("46", "전라남도", "전남");
        sido("47", "경상북도", "경북");
        sido("48", "경상남도", "경남");
        sido("50", "제주특별자치도", "제주", "제주도");
        sido("51", "강원특별자치도", "강원", "강원도");
        sido("52", "전북특별자치도", "전북", "전라북도");
    }

    private PolicyRegions() {
    }

    private static void sido(String code, String name, String... aliases) {
        SIDO_NAMES.put(code, name);
        SIDO_CODES.put(name, code);
        for (String alias : aliases) {
            SIDO_CODES.put(alias, code);
        }
    }

    /** 저장할 지역 범위: 모르면 null */
    public static String scope(List<Region> regions) {
        if (regions == null) {
            return null;
        }
        return (regions.isEmpty() ? RegionScope.NATIONWIDE : RegionScope.LOCAL).name();
    }

    /** 시도·시군구 이름(복지로 지자체). 시도를 모르면 null */
    public static List<Region> ofNames(String sidoName, String sigunguName) {
        String code = sidoName == null ? null : SIDO_CODES.get(sidoName.strip());
        if (code == null) {
            return null;
        }
        String sigungu = sigunguName == null || sigunguName.isBlank() ? null : sigunguName.strip();
        return List.of(new Region(code, sigungu == null ? SIDO_NAMES.get(code) : SIDO_NAMES.get(code) + " " + sigungu));
    }

    /**
     * 기관명에서 지역('서울특별시 마포구 복지정책과' → 11 서울특별시 마포구, '서울특별시교육청' → 11 서울특별시).
     * 첫 낱말이 시도가 아니면 null(지역 기관인지 모른다).
     */
    public static Region ofOrganization(String organization) {
        if (organization == null || organization.isBlank()) {
            return null;
        }
        String[] words = organization.strip().split("\\s+");
        String code = SIDO_CODES.get(words[0]);
        if (code == null) {
            return SIDO_NAMES.entrySet().stream()
                    .filter(sido -> words[0].startsWith(sido.getValue()))
                    .findFirst()
                    .map(sido -> new Region(sido.getKey(), sido.getValue()))
                    .orElse(null);
        }
        String name = SIDO_NAMES.get(code);
        if (words.length > 1) {
            String sigungu = words[1].endsWith("청") ? words[1].substring(0, words[1].length() - 1) : words[1];
            if (SIGUNGU.matcher(sigungu).matches()) {
                name += " " + sigungu;
            }
        }
        return new Region(code, name);
    }

    /**
     * 온통청년 지역 코드(쉼표로 이은 5자리 법정동 코드). 시도 코드로 끝나는 것('11000')은 시도로, 옛 강원·전북 코드는 지금 시도로 본다.
     * 시도 15곳 이상에 걸치면 전국, 아는 코드가 하나도 없으면 null.
     */
    public static List<Region> ofCodes(String codes) {
        if (codes == null || codes.isBlank()) {
            return null;
        }
        Map<String, Region> regions = new LinkedHashMap<>();
        List<String> sidos = new ArrayList<>();
        for (String raw : codes.split(",")) {
            String code = raw.strip();
            if (!CODE.matcher(code).matches()) {
                continue;
            }
            String sido = LEGACY_CODES.getOrDefault(code.substring(0, 2), code.substring(0, 2));
            String name = SIDO_NAMES.get(sido);
            if (name == null) {
                continue;
            }
            if (!sidos.contains(sido)) {
                sidos.add(sido);
            }
            boolean wholeSido = code.endsWith("000") || LEGACY_CODES.containsKey(code.substring(0, 2));
            String regionCode = wholeSido ? sido : code;
            regions.putIfAbsent(regionCode, new Region(regionCode, name));
        }
        if (sidos.size() >= NATIONWIDE_SIDO_COUNT) {
            return NATIONWIDE;
        }
        if (regions.isEmpty()) {
            return null;
        }
        // 시도 전체가 있으면 그 시도의 시군구는 뺀다
        regions.keySet().removeIf(code -> code.length() == 5 && regions.containsKey(code.substring(0, 2)));
        return List.copyOf(regions.values());
    }
}
