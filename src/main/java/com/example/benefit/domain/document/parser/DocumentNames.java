package com.example.benefit.domain.document.parser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 원문에 적힌 서류 이름을 서류 마스터(document_masters) 이름으로 바꾼다.
 * '주민등록표 등본', '통장(사본)', '재(휴)학증명서'처럼 띄어쓰기와 표기가 달라도 찾는다.
 * 이름이 비슷해도 다른 서류(건강보험 자격확인서, 법인등기부등본, 사망진단서, 장애인등록증 등)는 연결하지 않는다.
 */
public final class DocumentNames {

    /** 마스터에 없는 서류를 원문 그대로 모아 보여주는 줄 */
    public static final String OTHER = "그 밖의 서류";

    private static final String RESIDENT_COPY = "주민등록등본";
    private static final String RESIDENT_ABSTRACT = "주민등록초본";
    private static final String HEALTH_INSURANCE_PAYMENT = "건강보험료 납부확인서";
    private static final String LEASE = "임대차계약서 사본";
    private static final String RENT_TRANSFER = "월세 이체 내역";
    private static final String BANKBOOK = "통장 사본";
    private static final String IDENTIFICATION = "신분증 사본";
    private static final String EMPLOYMENT_INSURANCE = "고용보험 피보험자격 이력내역서";
    private static final String DIAGNOSIS = "진단서";

    /**
     * 마스터 이름과 다르게도 부르는 이름(띄어쓰기와 괄호를 뺀 모양). 어디에 적혀 있든 그 서류를 뜻하는 것만 둔다.
     * 원문에서 찾을 때와 올린 서류의 제목을 알아볼 때(서류 검토의 DocumentTitles) 함께 쓴다.
     */
    private static final Map<String, List<String>> ALIASES = Map.of(
            RESIDENT_COPY, List.of("주민등록표등본", "주민등록등본"),
            RESIDENT_ABSTRACT, List.of("주민등록표초본", "주민등록초본"),
            HEALTH_INSURANCE_PAYMENT, List.of("건강보험료납부확인서", "장기요양보험료납부확인서"),
            EMPLOYMENT_INSURANCE, List.of("피보험자격이력내역서"),
            LEASE, List.of("임대차계약서", "임대차표준계약서", "월세계약서", "전세계약서"),
            BANKBOOK, List.of("통장사본", "계좌개설확인서"),
            IDENTIFICATION, List.of("주민등록증"));

    /** 한 낱말로 두 서류를 적은 것을 잇는 글자. 예: "등·초본", "재학(졸업)증명서" */
    private static final String JOINT = "[\\s()·ㆍ․‧∙・･⋅∘•.,/]";
    private static final String CERTIFICATE = "증명\\s*(?:서(?!\\s*류)|원(?!본))?(?!\\s*(?:서류|자료|할|하|이\\s|가능|되|용|사진))";
    private static final String RESIDENT = "주민\\s*등[록롣롤로]\\s*(?:표\\s*)?\\(?\\s*";
    /** '주민등록 등·초본'처럼 등본과 초본 중 무엇인지, 둘 다인지 알 수 없는 표기 */
    private static final Pattern RESIDENT_EITHER = Pattern.compile(
            "(?:" + RESIDENT + "|(?<![가-힣]))(?:등" + JOINT + "*초|초" + JOINT + "*등)" + JOINT + "*본\\)?");
    /** '등기부 등본', '제적 등본'은 주민등록등본이 아니다. */
    private static final String ALONE = "(?<!(?:등기부|등기|법인|건물|토지|부동산|호적|제적|말소자|말소|대장|건축물|임야|선박)\\s{0,2})(?:(?<![가-힣])|(?<=또는|혹은|및|[등초]본))";

    /** 앞말을 살피는 (?<!…)은 느려서, 바로 뒤 글자가 맞는 자리에서만 보도록 (?=…)를 앞에 둔다. */
    private static final Map<String, Pattern> PATTERNS = new LinkedHashMap<>();

    static {
        put(RESIDENT_COPY, RESIDENT + "등\\s*본\\)?|주민\\s*등본|(?=등본)" + ALONE + "등본");
        put(RESIDENT_ABSTRACT, RESIDENT + "초\\s*본\\)?|주민\\s*초본|(?=초본)" + ALONE + "초본");
        put("가족관계증명서", "가족(?=[^,\\n]{0,14}관계)(?:관계|혼인|기본|입양|등록부|상세|일반|및|또는|" + JOINT + ")*+" + CERTIFICATE
                + "|가족\\s*관계\\s*등록\\s*(?:부|\\s*전산\\s*정보(?:\\s*자료)?)");
        put("기본증명서", "기본(?:가족|혼인|입양|관계|상세|일반|및|또는|" + JOINT + ")*+" + CERTIFICATE);
        put("혼인관계증명서", "혼인(?=[^,\\n]{0,14}관계)(?:관계|가족|기본|입양|상세|일반|및|또는|" + JOINT + ")*+" + CERTIFICATE);
        put("소득금액증명", "소득\\s*금액\\s*" + CERTIFICATE);
        put(HEALTH_INSURANCE_PAYMENT, "건강(?:" + JOINT + "|및|장기|요양|보험|료|국민)*?보험\\s*\\(?\\s*료?\\s*\\)?\\s*(?:납부|납입)\\s*(?:확인|증명|내역|사실)\\s*(?:서(?!\\s*류)|원)?"
                + "|(?=보험료)(?<=건강보험[^\\n]{0,24})보험료\\s*(?:납부|납입)\\s*(?:확인|증명)\\s*서(?!\\s*류)");
        put("건강보험 자격득실 확인서", "(?=[건자])(?:건강\\s*보험\\s*료?\\s*)?(?<!고용\\s?보험\\s{0,2})(?<!국민\\s?연금\\s{0,2})자격\\s*득실\\s*(?:확인|증명|내역|이력)?\\s*(?:서|원)?"
                + "|건강\\s*보험\\s*득실\\s*확인\\s*(?:서|원)");
        put("재학증명서", "재\\s*(?:\\(\\s*휴\\s*\\)|[·ㆍ/,․.]\\s*휴)?\\s*학(?:생|휴학|재적|적|졸업|예정|수료|성적|합격|입학|복학|및|또는|사실|" + JOINT + ")*+" + CERTIFICATE);
        put("성적증명서", "(?=성적)(?<!(?:어학|영어|외국어|수능|토익|토플|시험|검정|입상)\\s{0,2})성적(?:석차|재학|졸업|및|또는|" + JOINT + ")*+" + CERTIFICATE);
        put("졸업증명서", "졸업(?:예정|수료|재학|휴학|성적|장|및|또는|" + JOINT + ")*+" + CERTIFICATE);
        put(LEASE, "(?:임대차[^,\\n○※]{0,12}?계약\\s*서|(?:월세|전세|월\\s*임대|임[대차])\\s*계약\\s*서)(?!\\s*류)(?:\\s*\\(?\\s*사본\\)?)?|임대차\\s*계약(?=\\s*(?:및|증빙|사본|\\(|$))");
        put(RENT_TRANSFER, "(?:월세|월\\s*임[대차]료|임[대차]료|차임)[^,\\n○※]{0,10}?(?:이체|송금|납부|납입|지급|입금)[^,\\n○※]{0,8}?(?:내역서?|확인증|확인서|증명서?|증빙\\s*(?:서류|자료)?|영수증)");
        put(BANKBOOK, "통장\\s*(?:계좌\\s*)?(?:표지\\s*|앞면\\s*)?\\(?\\s*사본\\)?"
                + "|(?=통장)(?<!이\\s{0,2}[·ㆍ․,.]?\\s{0,2})(?<!마을\\s{0,2})통장(?!\\s*(?:님|번호|거래|내역|입금|입출금|이체|잔[액고]|회의|확인|협의|추천|날인|압류|사용|단체|사업|관리|으로|에|의\\s|이\\s|만\\s|[/·]))"
                + "|계좌\\s*(?:번호\\s*)?\\(?\\s*사본\\)?");
        put(IDENTIFICATION, "신분증(?:명서)?(?:\\s*\\(?\\s*사본\\)?)?");
        put(EMPLOYMENT_INSURANCE, "고용\\s*보험[^,\\n○※()]{0,12}?이력[^,\\n○※()]{0,4}?(?:내역|확인)\\s*(?:서|원)?|피\\s*보험\\s*자\\s*격?\\s*이력\\s*내역\\s*서?");
        put(DIAGNOSIS, "(?=진단)(?<!(?:사망|안전|건강|경영|기업|에너지|시설|구조|정밀|동물|가축|기술|직업|성능)\\s{0,2})진단\\s*서(?!\\s*류)");
        put("장애인증명서", "장애인\\s*(?:등록\\s*)?" + CERTIFICATE);
    }

    /** 다른 신분증과 함께 적을 때만 신분증으로 본다. 혼자 있으면 운전면허 반납 정책의 서류일 수 있다. */
    private static final Pattern DRIVER_LICENSE = Pattern.compile("(?:자동차\\s*)?운전\\s*면허증");
    private static final Pattern OTHER_IDENTIFICATION = Pattern.compile("신분증|주민\\s*등록증|여권");
    /** '등본상 주소', '가족관계증명서로 확인되지 않는', '진단서 발급 영수증'처럼 서류를 가리키기만 하는 말. 내라는 서류가 아니다. */
    private static final Pattern REFERENCE = Pattern.compile("^\\s*(?:발급\\s*(?:비용?|수수료|영수증)|상(?![가-힣]*세)|에(?!\\s*한)|으로|로(?!\\s*제출)|만으로|을?\\s*통(?:해|하여))(?!\\s*대체)");
    /** 겹쳐 적은 두 서류가 둘 중 하나라는 표기. 예: "재학(졸업)증명서" */
    private static final Pattern ONE_OF_TWO = Pattern.compile("[(/]|또는");

    private DocumentNames() {
    }

    /** 원문에서 찾은 서류 이름. either는 '등·초본', '재학(졸업)증명서'처럼 두 서류 중 무엇인지 알 수 없는 표기다. */
    record Mention(String name, int start, int end, boolean either) {

        private boolean overlaps(Mention other) {
            return start < other.end && other.start < end;
        }
    }

    /** 원문에서 찾는 서류. 서류 마스터(document_masters)의 이름과 같아야 한다. */
    static Set<String> all() {
        return Stream.concat(PATTERNS.keySet().stream(), Stream.of(OTHER)).collect(Collectors.toSet());
    }

    /** 마스터 이름과 다르게도 부르는 이름들. 없으면 빈 목록. */
    public static List<String> aliasesOf(String name) {
        return ALIASES.getOrDefault(name, List.of());
    }

    private static void put(String name, String regex) {
        PATTERNS.put(name, Pattern.compile(regex + aliasesOf(name).stream().map(alias -> "|" + spaced(alias)).collect(Collectors.joining())));
    }

    /** 띄어 써도 찾는 정규식. '임대차계약서류', '주민등록증명서'처럼 다른 말로 이어지는 것은 뺀다. */
    private static String spaced(String alias) {
        return String.join("\\s*", alias.split("")) + "(?!\\s*[류명])";
    }

    /** 내라고 적은 서류들. 앞에서부터 찾은 순서대로. */
    static List<Mention> find(String text) {
        List<Mention> mentions = new ArrayList<>();
        Matcher either = RESIDENT_EITHER.matcher(text);
        while (either.find()) {
            add(mentions, text, RESIDENT_COPY, either, true);
            add(mentions, text, RESIDENT_ABSTRACT, either, true);
        }
        PATTERNS.forEach((name, pattern) -> {
            Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                add(mentions, text, name, matcher, false);
            }
        });
        if (OTHER_IDENTIFICATION.matcher(text).find()) {
            Matcher license = DRIVER_LICENSE.matcher(text);
            while (license.find()) {
                add(mentions, text, IDENTIFICATION, license, false);
            }
        }
        mentions.sort(Comparator.comparingInt(Mention::start).thenComparingInt(Mention::end));
        return mentions;
    }

    private static void add(List<Mention> mentions, String text, String name, Matcher matcher, boolean either) {
        if (REFERENCE.matcher(text.substring(matcher.end())).find()) {
            return;
        }
        Mention mention = new Mention(name, matcher.start(), matcher.end(), either);
        for (int i = 0; i < mentions.size() && !either; i++) {
            Mention found = mentions.get(i);
            if (!found.overlaps(mention)) {
                continue;
            }
            if (found.name().startsWith("주민등록")) {
                return; // '등·초본'의 '초본'을 한 번 더 찾은 것
            }
            if (ONE_OF_TWO.matcher(text.substring(Math.min(found.start(), mention.start()), Math.max(found.end(), mention.end()))).find()) {
                mentions.set(i, new Mention(found.name(), found.start(), found.end(), true));
                mention = new Mention(name, mention.start(), mention.end(), true);
            }
        }
        mentions.add(mention);
    }

    /** 기관이 떼어 주는 증명서인지. "모든 서류는 1개월 이내 발급분"이나 행정정보 공동이용은 증명서에만 걸린다. */
    public static boolean isCertificate(String name) {
        return !List.of(LEASE, RENT_TRANSFER, BANKBOOK, IDENTIFICATION, DIAGNOSIS).contains(name);
    }

    /** 낸 기간이 곧 서류의 기간인 서류인지. 예: "최근 3개월 월세 이체 내역" */
    static boolean isPaymentHistory(String name) {
        return List.of(RENT_TRANSFER, HEALTH_INSURANCE_PAYMENT).contains(name);
    }
}
