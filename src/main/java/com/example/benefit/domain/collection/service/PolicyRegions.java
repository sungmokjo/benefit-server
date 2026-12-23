package com.example.benefit.domain.collection.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 정책의 대상 지역(DAT-01). 두 칸에 나눠 담는다({@link Target}).
 * <ul>
 *     <li>policies.region_code: 정책 검색의 지역 필터(API-036)가 쓰는 코드 하나. null이면 전국, 2자리면 시·도 전역, 5자리면 그 시·군·구다
 *     (행정표준 법정동 코드 앞자리). 하나로 적을 수 없으면 넓혀 담는다: 한 시도 안의 여러 시군구와 구가 있는 시(수원시)는 그 시도,
 *     여러 시도에 걸치면 전국(null). 지역을 알 수 없을 때도 null이다.</li>
 *     <li>policies.region_codes: region_code가 실제보다 넓을 때 대상 지역을 모두 적은 것. 자격 판정(ELG-01)은 이것을 먼저 본다.</li>
 *     <li>시도는 이름(정식·옛 이름·줄임)과 코드를 모두 안다. 강원·전북은 옛 코드(42·45)·옛 이름도 지금 코드(51·52)로 바꾼다.</li>
 *     <li>광주광역시(29)와 전라남도(46)는 2026-07-01에 전남광주통합특별시(12)가 됐다. 옛 이름·옛 코드도 지금 코드로 바꾸고,
 *     시군구 코드는 같은 곳의 지금 코드로 바꾼다(광주 북구 29170 → 12300).</li>
 *     <li>시군구는 이름과 코드를 모두 안다(SigunguCodes). 모르는 이름이면 시도까지만 담는다.</li>
 * </ul>
 */
public final class PolicyRegions {

    private static final Map<String, String> SIDO_NAMES = new LinkedHashMap<>();
    private static final Map<String, String> SIDO_CODES = new HashMap<>();
    /** 없어진 시도의 정식 이름. 이 이름으로 시작하는 기관명('광주광역시교육청')도 지금 시도로 안다. */
    private static final Map<String, String> FORMER_NAMES = Map.of("광주광역시", "12", "전라남도", "12");
    private static final Map<String, String> LEGACY_CODES = Map.of("42", "51", "45", "52", "29", "12", "46", "12");
    /** 옛 광주·전남 시군구 코드 → 지금 코드. 행정표준코드관리시스템(code.go.kr) 법정동코드에서 이름이 같은 시군구끼리 이었다(인천 동구만 예외). */
    private static final Map<String, String> LEGACY_SIGUNGU_CODES = Map.ofEntries(
            Map.entry("29110", "12210"), // 동구
            Map.entry("29140", "12240"), // 서구
            Map.entry("29155", "12270"), // 남구
            Map.entry("29170", "12300"), // 북구
            Map.entry("29200", "12330"), // 광산구
            Map.entry("46110", "12110"), // 목포시
            Map.entry("46130", "12130"), // 여수시
            Map.entry("46150", "12150"), // 순천시
            Map.entry("46170", "12170"), // 나주시
            Map.entry("46230", "12190"), // 광양시
            Map.entry("46710", "12710"), // 담양군
            Map.entry("46720", "12720"), // 곡성군
            Map.entry("46730", "12730"), // 구례군
            Map.entry("46770", "12740"), // 고흥군
            Map.entry("46780", "12750"), // 보성군
            Map.entry("46790", "12760"), // 화순군
            Map.entry("46800", "12770"), // 장흥군
            Map.entry("46810", "12780"), // 강진군
            Map.entry("46820", "12790"), // 해남군
            Map.entry("46830", "12800"), // 영암군
            Map.entry("46840", "12810"), // 무안군
            Map.entry("46860", "12820"), // 함평군
            Map.entry("46870", "12830"), // 영광군
            Map.entry("46880", "12840"), // 장성군
            Map.entry("46890", "12850"), // 완도군
            Map.entry("46900", "12860"), // 진도군
            Map.entry("46910", "12870"), // 신안군
            Map.entry("28140", "28125")); // 인천 동구 → 제물포구
    /** 2026-07-01에 두 구로 나뉜 인천 중구(제물포구·영종구)와 서구(서해구·검단구). 어느 구인지 몰라 인천 전역으로 본다. */
    private static final Set<String> SPLIT_CODES = Set.of("28110", "28260");
    private static final String INCHEON = "28";
    /** 그때 새로 생긴 인천의 구 */
    private static final Set<String> NEW_INCHEON_CODES = Set.of("28125", "28155", "28275", "28290");
    /** 원천이 시도 전역을 이만큼 적었으면 전국으로 본다(시도 16곳 가운데). */
    private static final int MOST_SIDOS = 12;
    /** 시군구가 이만큼 되는 시도라야 한 곳만 빠진 것을 원천이 빠뜨린 것으로 본다. */
    private static final int MANY_SIGUNGU = 10;
    private static final Pattern CODE = Pattern.compile("\\d{5}");
    private static final Pattern AREA_CODE = Pattern.compile("\\d{2}|\\d{5}");
    /** 세종은 시군구가 하나(세종시)뿐이라 이 코드가 곧 시도 전역이다. */
    private static final String SEJONG_SIGUNGU = "36110";

    static {
        sido("11", "서울특별시", "서울", "서울시");
        sido("12", "전남광주통합특별시", "전남광주", "광주광역시", "광주", "전라남도", "전남");
        sido("26", "부산광역시", "부산", "부산시");
        sido("27", "대구광역시", "대구", "대구시");
        sido("28", "인천광역시", "인천", "인천시");
        sido("30", "대전광역시", "대전", "대전시");
        sido("31", "울산광역시", "울산", "울산시");
        sido("36", "세종특별자치시", "세종", "세종시");
        sido("41", "경기도", "경기");
        sido("43", "충청북도", "충북");
        sido("44", "충청남도", "충남");
        sido("47", "경상북도", "경북");
        sido("48", "경상남도", "경남");
        sido("50", "제주특별자치도", "제주", "제주도");
        sido("51", "강원특별자치도", "강원", "강원도");
        sido("52", "전북특별자치도", "전북", "전라북도");
    }

    private PolicyRegions() {
    }

    /**
     * 정책의 대상 지역.
     *
     * @param code  정책 검색이 쓰는 지역 코드 하나(policies.region_code). null이면 전국
     * @param codes 코드 하나로 다 적을 수 없는 대상 지역 전체(policies.region_codes, 쉼표로 이은 코드). code로 충분하면 null
     */
    public record Target(String code, String codes) {
        public static final Target NATIONWIDE = new Target(null, null);
    }

    private static void sido(String code, String name, String... aliases) {
        SIDO_NAMES.put(code, name);
        SIDO_CODES.put(name, code);
        for (String alias : aliases) {
            SIDO_CODES.put(alias, code);
        }
    }

    /** 시도 이름(정식·옛 이름·줄임)의 시도 코드. 모르는 이름이면 null */
    public static String ofSido(String sidoName) {
        return sidoName == null ? null : SIDO_CODES.get(sidoName.strip());
    }

    /** 시도와 시군구 이름의 대상 지역. 시군구를 모르면 그 시도, 시도를 모르면 전국 */
    public static Target ofNames(String sidoName, String sigunguName) {
        String sido = ofSido(sidoName);
        if (sido == null) {
            return Target.NATIONWIDE;
        }
        String sigungu = sigunguName == null ? null : SigunguCodes.codeOf(sido, sigunguName.strip());
        if (sigungu == null) {
            return new Target(sido, null);
        }
        return SigunguCodes.districtsOf(sigungu).isEmpty() ? new Target(sigungu, null) : new Target(sido, sigungu);
    }

    /**
     * 기관명이 지역 기관이면 그 지역('서울특별시 마포구 복지정책과' → 마포구, '서울특별시교육청' → 서울).
     * 첫 낱말이 시도가 아니면 전국(지역 기관인지 모른다).
     */
    public static Target ofOrganization(String organization) {
        if (organization == null || organization.isBlank()) {
            return Target.NATIONWIDE;
        }
        String[] words = organization.strip().split("\\s+");
        String sido = SIDO_CODES.get(words[0]);
        if (sido != null) {
            boolean district = words.length > 2 && SigunguCodes.codeOf(sido, words[1] + " " + words[2]) != null;
            return ofNames(words[0], district ? words[1] + " " + words[2] : words.length > 1 ? words[1] : null);
        }
        return new Target(Stream.concat(
                        SIDO_NAMES.entrySet().stream().map(name -> Map.entry(name.getValue(), name.getKey())),
                        FORMER_NAMES.entrySet().stream())
                .filter(name -> words[0].startsWith(name.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null), null);
    }

    /**
     * 온통청년 거주지역 코드(쉼표로 이은 5자리 법정동 코드)의 대상 지역. 시도 코드로 끝나는 것('11000')과 옛 강원·전북 코드는
     * 그 시도 전역으로, 옛 광주·전남 코드는 같은 시군구의 지금 코드로 본다. 알아볼 코드가 하나도 없으면 주관기관의 지역이다.
     * <p>
     * 원천이 몇 곳을 빠뜨리는 일이 있어(충남 정책 약 100개에 서산시만 없다) 거의 다 있으면 전체로 본다: 한 시도에서 한 곳만 빠졌으면 그 시도 전역,
     * 시도 전역이 {@value #MOST_SIDOS}곳 이상이면 전국. 다만 빠진 곳이 주관기관의 지역이면 다른 지역 사람만 받는 정책('대구 외 거주 청년')이라 적힌 대로 담는다.
     *
     * @param organization 주관기관의 지역({@link #ofOrganization})
     */
    public static Target ofCodes(String codes, Target organization) {
        if (codes == null) {
            return organization;
        }
        // 시도 → 그 시도의 대상 지역(시도 전역이면 시도 코드)
        Map<String, Set<String>> areas = new TreeMap<>();
        for (String raw : codes.split(",")) {
            String code = raw.strip();
            String area = CODE.matcher(code).matches() ? normalize(code) : null;
            if (area != null) {
                areas.computeIfAbsent(area.substring(0, 2), sido -> new TreeSet<>()).add(area);
            }
        }
        if (areas.isEmpty()) {
            return organization;
        }
        String home = organization.codes() != null ? organization.codes() : organization.code();
        List<String> all = areas.entrySet().stream()
                .flatMap(entry -> simplify(entry.getKey(), entry.getValue(), home).stream())
                .toList();
        boolean homeExcluded = home != null
                && all.stream().noneMatch(area -> home.startsWith(area) || area.startsWith(home) || isDistrictOf(area, home));
        if (!homeExcluded && all.stream().filter(area -> area.length() == 2).count() >= MOST_SIDOS) {
            return Target.NATIONWIDE;
        }
        String code = areas.size() > 1 ? null
                : all.size() == 1 && SigunguCodes.districtsOf(all.getFirst()).isEmpty() ? all.getFirst()
                : areas.keySet().iterator().next();
        String joined = String.join(",", all);
        return new Target(code, joined.equals(code) ? null : joined);
    }

    /** 한 시도 안의 대상 지역을 줄인다: 모든 시군구가 있으면(한 곳만 빠졌어도) 그 시도, 한 시의 구가 모두 있으면 그 시. */
    private static Collection<String> simplify(String sido, Set<String> areas, String home) {
        if (areas.contains(sido)) {
            return List.of(sido);
        }
        Set<String> simplified = new TreeSet<>(areas);
        for (String sigungu : SigunguCodes.of(sido)) {
            List<String> districts = SigunguCodes.districtsOf(sigungu);
            if (!districts.isEmpty() && (areas.contains(sigungu) || areas.containsAll(districts))) {
                districts.forEach(simplified::remove);
                simplified.add(sigungu);
            }
        }
        Set<String> missing = new HashSet<>(SigunguCodes.of(sido));
        boolean manySigungu = missing.size() >= MANY_SIGUNGU;
        missing.removeAll(simplified);
        // 온통청년은 2026-07-01 전의 인천 목록을 바꾸면서 새로 생긴 구 일부를 빠뜨렸다. 하나라도 있으면 나머지도 있는 것으로 본다.
        if (sido.equals(INCHEON) && simplified.stream().anyMatch(NEW_INCHEON_CODES::contains)) {
            missing.removeAll(NEW_INCHEON_CODES);
        }
        boolean omitted = manySigungu && missing.size() == 1 && !missing.contains(home);
        return missing.isEmpty() || omitted ? List.of(sido) : simplified;
    }

    /**
     * 비교용으로 맞춘 지역 코드(정책 대상 지역과 회원 거주지에 같이 쓴다). 2자리면 시도, 5자리면 시군구.
     * 시도 전역 코드('11000'), 옛 강원·전북 코드(42·45), 세종시(36110)는 그 시도 코드로 줄인다.
     * 옛 광주·전남 코드(29·46)는 지금 시도 코드(12)나 같은 시군구의 지금 코드로 바꾼다.
     * 둘로 나뉜 옛 인천 중구·서구는 인천 전역으로 본다.
     * 2·5자리 숫자가 아니거나 모르는 시도면 null.
     */
    public static String normalize(String code) {
        String value = code == null ? "" : current(code.strip());
        if (!AREA_CODE.matcher(value).matches()) {
            return null;
        }
        String prefix = value.substring(0, 2);
        String sido = LEGACY_CODES.getOrDefault(prefix, prefix);
        if (!SIDO_NAMES.containsKey(sido)) {
            return null;
        }
        boolean wholeSido = value.length() == 2 || value.endsWith("000") || LEGACY_CODES.containsKey(prefix)
                || value.equals(SEJONG_SIGUNGU) || SPLIT_CODES.contains(value);
        return wholeSido ? sido : value;
    }

    /** 쉼표로 이은 지역 코드를 비교용으로 맞춘 목록. 모르는 코드는 빠진다. */
    public static List<String> normalizeAll(String codes) {
        return codes == null ? List.of() : Stream.of(codes.split(","))
                .map(PolicyRegions::normalize)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    /**
     * 시(city)에 있는 구인지(수원시 41110 ⊃ 장안구 41111). 코드표에 없는 새 코드면 코드 모양으로 본다:
     * 구가 있는 시는 끝자리가 0이고 그 구들은 앞 네 자리가 같다.
     */
    public static boolean isDistrictOf(String code, String city) {
        if (SigunguCodes.nameOf(code) != null && SigunguCodes.nameOf(city) != null) {
            return SigunguCodes.districtsOf(city).contains(code);
        }
        return city.length() == 5 && city.endsWith("0") && !code.equals(city) && code.startsWith(city.substring(0, 4));
    }

    /** 두 지역이 겹치는지: 같은 곳이거나 한쪽이 다른 쪽을 포함한다(서울 ⊃ 마포구, 수원시 ⊃ 장안구). 둘 다 {@link #normalize}로 맞춘 코드다. */
    public static boolean overlaps(String one, String other) {
        return one.startsWith(other) || other.startsWith(one) || isDistrictOf(one, other) || isDistrictOf(other, one);
    }

    /** 구가 있는 시의 코드(장안구 41111 → 수원시 41110). 구가 아니면 그대로 */
    public static String cityOf(String code) {
        return SigunguCodes.cityOf(code);
    }

    /** 그 지역과 그 안의 지역 코드가 모두 이것으로 시작한다. 구가 있는 시는 앞 네 자리(수원시 41110 → 4111), 나머지는 코드 그대로 */
    public static String prefixOf(String code) {
        return SigunguCodes.districtsOf(code).isEmpty() ? code : code.substring(0, 4);
    }

    /** 시군구 코드의 이름('마포구', '수원시 장안구'). 시도 코드거나 모르는 코드면 null */
    public static String sigunguName(String code) {
        return SigunguCodes.nameOf(code);
    }

    /** 시도의 시군구 코드 → 이름(코드 순서). 구가 있는 시는 시와 구가 모두 있다. 세종이거나 모르는 시도면 비어 있다. */
    public static Map<String, String> sigunguNames(String sido) {
        return SigunguCodes.namesOf(sido);
    }

    /** 옛 시군구 코드면 지금 코드, 아니면 그대로 */
    private static String current(String code) {
        return LEGACY_SIGUNGU_CODES.getOrDefault(code, code);
    }

    /** 지역 코드가 속한 시도의 정식 이름(옛 코드는 지금 이름). 모르는 코드면 null */
    public static String sidoName(String code) {
        String normalized = normalize(code);
        return normalized == null ? null : SIDO_NAMES.get(normalized.substring(0, 2));
    }
}
