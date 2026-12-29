package com.example.benefit.domain.comparison.service;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 지원의 종류. 정책 이름과 공고의 제한 문장이 같은 종류를 말하는지 본다("타 장학금 중복 불가"와 '국가장학금').
 * 종류를 정하지 못하는 정책도 많다. 그런 정책은 이름이 문장에 그대로 나올 때만 이어진다({@link DuplicateLimits}).
 */
enum AidKind {

    /** 종류 안에 서로 다른 지원이 많아서({@code broad}) "다른", "유사"처럼 넓게 가리킬 때만 그 종류 전체로 본다. */
    SCHOLARSHIP(true, "(?<!국가 ?)장학(?!관|재단|회)|학자금(?! ?(?:대출|이자))|(?<!초과 ?)등록금(?! ?대출)|(?<!대|유아 ?)학비", "(?:등록금|수업료)[을를의]? ?전액|등록금 ?성"),
    STUDENT_LOAN(false, "학자금 ?(?:대출|이자)"),
    NATIONAL_SCHOLARSHIP(false, "국가 ?장학금"),

    MONTHLY_RENT(false, "월세|월 ?임[차대]료|주[거택] ?임[차대]료|주거비", "주거 ?(?:지원|관련|안정)|주택 ?지원"),
    HOUSING_LOAN(false, "보증금|전세(?!계|버스)|버팀목|주거 ?자금|주택 ?(?:자금|구입)", "주거 ?(?:지원|관련|안정)|주택 ?지원"),
    HOUSING_BENEFIT(false, "주거 ?급여(?! ?수급)", "주거 ?급여"),
    HOUSE_REPAIR(false, "주택 ?(?:개조|개량|수리|개선)|집 ?수리|주거 ?환경 ?개선|편의 ?시설 ?설치|수선 ?유지"),
    MOVING(false, "이사 ?비|이주 ?비|중개 ?보수"),

    ASSET(false, "자산 ?형성|저축 ?계좌|희망 ?저축|내일 ?저축|내일 ?채움|도약 ?계좌|미래 ?적금|(?:키움|모아|드림|디딤돌|청년|희망|노동자|두배|\\)) ?통장"),
    JOB_SEEKING(true, "구직 ?(?:활동|촉진|지원금|수당)|취업 ?(?:준비|활동|촉진|성공|장려)[^\\n]{0,6}(?:금|수당|비)|청년 ?수당|청년 ?도전 ?지원|면접 ?(?:수당|비)"),
    UNEMPLOYMENT(false, "실업 ?급여|구직 ?급여"),
    NATIONAL_EMPLOYMENT(false, "국민 ?취업 ?지원"),
    PUBLIC_JOB(false, "(?:공공|직접|노인|재정 ?지원) ?일자리|공공 ?근로|일자리 ?사업"),
    STARTUP(true, "창업(?!농)"),
    BUSINESS_LOAN(false, "경영 ?안정 ?자금|이차 ?보전|특례 ?보증"),
    EXPORT(false, "수출(?! ?실적)"),
    FARM(true, "영농 ?정착|청년 ?(?:창업)?농|창업농|후계농|귀농|귀어|귀촌"),
    FARMER_ALLOWANCE(false, "농(?:어)?민 ?수당|농어업인 ?수당|어업인 ?수당|기본 ?소득"),

    BASIC_PENSION(false, "기초 ?연금"),
    DISABILITY_PENSION(false, "장애인 ?연금"),
    EMERGENCY(false, "긴급 ?(?:복지|생계)"),
    ENERGY(true, "난방|월동비|연료비|냉방비|연탄|전기 ?요금|가스 ?요금"),
    ENERGY_VOUCHER(false, "에너지 ?(?:바우처|이용권)"),
    TRANSPORT(false, "교통비|교통 ?카드|K-?패스|알뜰 ?교통|무상 ?교통|버스 ?(?:비|요금|무료)"),
    CULTURE(false, "문화 ?누리|문화 ?이용권|문화비"),
    SPORTS(false, "스포츠 ?강좌|스포츠 ?이용권"),
    LIFELONG_LEARNING(false, "평생 ?(?:교육|학습) ?(?:이용권|바우처)"),
    EXAM_FEE(false, "응시료|자격증|어학 ?시험"),
    FOOD_BOX(false, "농식품 ?바우처|꾸러미|영양 ?플러스|친환경 ?농산물|식품 ?지원"),
    MEAL(false, "급식|도시락|식사|반찬|결식|식비"),

    POSTPARTUM(false, "산후 ?조리|산모"),
    BIRTH(true, "출산 ?(?:축하|장려|지원|급여|비)|출생 ?(?:축하|장려|지원)"),
    FIRST_MEETING(false, "첫 ?만남"),
    CHILDBIRTH_BENEFIT(false, "해산 ?(?:급여|비)"),
    INFERTILITY(false, "난임"),
    CHILD_RAISING(true, "양육 ?(?:비|보조금|지원)|자녀 ?양육|보육 ?지원"),
    HOME_RAISING(false, "양육 ?수당"),
    CHILDCARE_FEE(false, "보육료|유아 ?학비"),
    PARENT_BENEFIT(false, "부모 ?급여|영아 ?수당"),
    CHILD_SITTER(false, "아이 ?돌봄"),
    CHILD_ALLOWANCE(false, "아동 ?수당"),
    DIAPER(false, "기저귀|분유"),
    ADOPTION(false, "입양"),
    PARENTAL_LEAVE(false, "육아 ?휴직"),
    SCHOOL_UNIFORM(false, "교복|입학 ?(?:준비|축하|지원)금"),
    SANITARY(false, "생리 ?용품"),
    MARRIAGE(false, "결혼 ?(?:장려|지원|축하|비용|식)"),
    MOVING_IN(false, "전입 ?(?:장려|지원|축하|정착|학생|세대)|주소 ?전입"),

    CARE(true, "(?<!아이 ?)돌봄|간병|가사 ?(?:지원|서비스)|방문 ?요양|재가 ?(?:서비스|급여|복지)"),
    ACTIVITY_SUPPORT(false, "장애인 ?활동 ?지원|활동 ?지원 ?급여"),
    LONG_TERM_CARE(false, "장기 ?요양"),
    MEDICAL(true, "의료비|치료비|진료비|검사비|수술비|병원비"),
    MENTAL_HEALTH(false, "심리 ?(?:상담|지원|치료)|정신 ?건강"),
    HEARING_AID(false, "보청기"),
    WALKER(false, "보행 ?(?:보조)?기"),
    ASSISTIVE_DEVICE(false, "보조 ?(?:공학)?기기"),
    GLASSES(false, "안경"),
    DENTURE(false, "틀니|임플란트"),
    VETERAN_ALLOWANCE(true, "(?:보훈|유공자|보국 ?수훈|참전)[가-힣 ]{0,8}수당"),
    FUNERAL(false, "장제 ?(?:비|급여)|장례|화장 ?(?:장려|비|지원)|봉안"),
    /** 재해·상해·고용보험료 지원은 정책마다 다른 보험이라 종류로 묶지 않는다. */
    HEALTH_INSURANCE_FEE(false, "(?:건강|요양) ?보험료");

    /**
     * 뒤에 "수급자로서", "수급자 중", "수급자 (단, …)"가 오면 그 지원을 받는 사람이어야 한다는 조건이라 제한하는 지원이 아니다.
     * "수급자 중복 지원 불가", "수급자로 확인된 자 제외"는 제한이다.
     */
    static final String NOT_REQUIRED = "(?![^\\n,./]{0,12}(?:자|가구|학생|세대)(?:로서"
            + "|로(?= )(?! (?:확인|선정|판정|결정|등록|밝혀)[^\\n]{0,15}(?:제외|불가))| ?중(?!복| ?인)| ?\\((?:단|다만)))";
    /** 넓은 종류 앞에 있어야 하는 말 */
    private static final String WIDE_BEFORE = "(?:(?<![가-힣])타(?= ?[가-힣])|다른|유사|기타|외부|교외|정부|지자체|자치단체|로부터)[^\\n,]{0,20}?";

    /** 문장의 "「주거비 장학금」 장학생"은 월세 지원이 아니라 이름이 그런 장학금 하나를 말한다. */
    private static final String NOT_A_SCHOLARSHIP = "(?! ?(?:지원 ?)?장학)";
    /** 지원받는 사람을 적은 말. 문장은 대학생 교통비를 말하는데 임신부 교통비 지원이면 다른 지원이다. */
    private static final List<Pattern> PEOPLE = Stream.of("대학|재학생|청년", "임[신산]부|산모", "난임", "노인|어르신|경로", "장애인",
            "청소년|학교 ?밖", "한부모", "신혼", "유공자|보훈|참전", "농(?:어)?업인|농민", "아동|어린이|영유아|신생아").map(Pattern::compile).toList();
    private static final int PEOPLE_BEFORE = 14;

    private final Pattern name;
    private final Pattern mention;
    private final Pattern limit;

    AidKind(boolean broad, String name) {
        this(broad, name, null);
    }

    /** @param limitOnly 정책 이름에는 쓰지 않고 제한 문장에서만 이 종류로 보는 말. 그 말만으로 이 종류를 넓게 가리킨다 */
    AidKind(boolean broad, String name, String limitOnly) {
        String more = limitOnly == null ? "" : "|" + limitOnly;
        this.name = Pattern.compile(name);
        this.mention = Pattern.compile("(?:" + name + more + ")" + NOT_REQUIRED);
        this.limit = Pattern.compile("(?:" + (broad ? WIDE_BEFORE : "") + "(?:" + name + ")" + more + ")" + NOT_A_SCHOLARSHIP + NOT_REQUIRED);
    }

    /** 이 이름의 정책이 주는 지원의 종류. 이름만으로 모르면 기관 이름이 장학재단·장학회인지 본다. */
    static Set<AidKind> of(String policyName, String organization) {
        Set<AidKind> kinds = EnumSet.noneOf(AidKind.class);
        for (AidKind kind : values()) {
            if (policyName != null && kind.name.matcher(policyName).find()) {
                kinds.add(kind);
            }
        }
        if (kinds.isEmpty() && organization != null && organization.contains("장학")) {
            kinds.add(SCHOLARSHIP);
        }
        Set.copyOf(kinds).stream().map(AidKind::family).filter(Objects::nonNull).forEach(kinds::add);
        return kinds;
    }

    /** 이름을 따로 부르는 지원이 속한 넓은 종류. "해산급여 중복 불가"는 해산급여만, "타 출산 지원 중복 불가"는 첫만남이용권도 가리킨다. */
    private AidKind family() {
        return switch (this) {
            case NATIONAL_SCHOLARSHIP -> SCHOLARSHIP;
            case ENERGY_VOUCHER -> ENERGY;
            case FIRST_MEETING, CHILDBIRTH_BENEFIT -> BIRTH;
            case HOME_RAISING, CHILDCARE_FEE, PARENT_BENEFIT, CHILD_SITTER -> CHILD_RAISING;
            default -> null;
        };
    }

    /** 이 종류의 지원을 제한하는 말인지. 넓은 종류는 "타 장학금", "다른 출산 지원"처럼 넓게 가리켜야 한다. */
    boolean limitedBy(String sentence) {
        return limit.matcher(sentence).find();
    }

    /** 문장이 이 종류를 적으면서 이 이름의 정책과는 다른 사람이 받는 지원을 말하는지. "관외 대학생 교통비 지원"과 '임신부 교통비 지원' */
    boolean isForOthers(String sentence, String policyName) {
        Set<Integer> receivers = people(policyName);
        return !receivers.isEmpty() && limit.matcher(sentence).results().allMatch(found -> {
            String before = sentence.substring(Math.max(0, found.start() - PEOPLE_BEFORE), found.start()).replaceFirst(".*[,/()\\n]", "");
            Set<Integer> named = people(before + found.group());
            return !named.isEmpty() && Collections.disjoint(named, receivers);
        });
    }

    private static Set<Integer> people(String text) {
        return IntStream.range(0, PEOPLE.size()).filter(i -> PEOPLE.get(i).matcher(text).find()).boxed().collect(Collectors.toSet());
    }

    /** 특정한 지원 하나를 부르는 종류인지. "월세"는 여러 지원이 함께 쓰는 말이고 "구직급여"는 한 지원의 이름이다. */
    boolean isOneProgramme() {
        return switch (this) {
            case NATIONAL_SCHOLARSHIP, HOUSING_BENEFIT, UNEMPLOYMENT, NATIONAL_EMPLOYMENT, BASIC_PENSION, DISABILITY_PENSION, ENERGY_VOUCHER,
                 FIRST_MEETING, CHILDBIRTH_BENEFIT, HOME_RAISING, PARENT_BENEFIT, CHILD_SITTER, ACTIVITY_SUPPORT, LONG_TERM_CARE -> true;
            default -> false;
        };
    }

    boolean mentionedIn(String text) {
        return mention.matcher(text).find();
    }

    /** 이 종류를 가리키는 말. 특정한 지원 하나의 이름과 같은 종류에만 쓴다. */
    Pattern mention() {
        return mention;
    }
}
