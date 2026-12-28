package com.example.benefit.domain.document.parser;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 구비서류 원문에 자주 나오는 말(조건, 선택, 택1, 공무원 확인, 유효기간)과 서류 이름처럼 보이는 말을 알아본다. */
final class DocumentPhrases {

    /** 그 사람만 내는 서류를 알리는 말. 예: "재학증명서(재학생)", "신혼부부: 혼인관계증명서" */
    private static final String GROUP = "(?:재학생|신입생|대학생|대학원생|전문대생|고등학생|중학생|초등학생|졸업생|졸업자|졸업\\s*예정자|수료생|수료자|휴학생|복학생|편입생|취업자|미취업자|구직자"
            + "|근로자|재직자|직장인|사업자|법인|자영업자|소상공인|농업인|어업인|임업인|귀농인|귀촌인|귀어인|다자녀|다둥이|신혼\\s*부부|예비\\s*부부|맞벌이|한\\s*부모"
            + "|다문화|장애인|수급자|차상위|유공자|기혼자|미혼자|임차인|임차\\s*가구|외국인|결혼\\s*이민자|북한\\s*이탈\\s*주민|미성년자|해당자|직장\\s*가입자|지역\\s*가입자"
            + "|피부양자|세대\\s*분리|분리\\s*세대|프리랜서|무직자|예체능|특기자|유족|상속인|대리인)";
    private static final String SI = "\\s*시(?=$|[\\s,.:;)\\]/에만는의])";
    /** 어떤 때에만 내는 서류인지 알리는 말. '신청 시', '제출 시', '발급 시'처럼 누구에게나 해당하는 때는 넣지 않는다. */
    private static final Pattern CONDITION = Pattern.compile("경우(?:에는|에만|에|만)?(?!\\s*따라)|한\\s*함(?![가-힣])|한하여|한한(?=\\s)|한해서?(?=[\\s,)]|$)|한정(?![가-힣]*\\s*수량)"
            + "|해당\\s*(?:자(?=[만는에의]|[^가-힣]|$)|시(?!\\s*[·ㆍ/,.]?\\s*(?:군|도|청|구|민|장))|가구|업체|기업|세대|학생|유형|사항(?!\\s*없))|해당되면"
            + "|필요" + SI + "|필요하면"
            + "|(?:일|인|없을|있을|아닐|않을|못할|다를|어려울|청구할)\\s*때(?:에는|에만|에|는|만)?(?![가-힣])"
            + "|(?:대리(?:인)?|위임|미성년자?|외국인|가족|유족|단체|법인|온라인|인터넷|방문|우편|팩스|오프라인|보호자|배우자)\\s*(?:신청|접수|방문|수령|제출|신고|청구|발급|이용)" + SI
            + "|(?:대리|대리인|위임|미제출|미동의|비동의|부동의|동의|불가|불가능|청구|등록|발생|거주|지급|선정|가입|미가입|변경|요청|분실|휴직|연계|계약|분리|임차|임대|보유|구입|사망|부재"
            + "|전입|출생신고|출산|입금|희망|해지|퇴사|이직|재직|졸업|구매|설치|정산|완료|갱신|연장|추가|미달|초과|불일치|상이|누락|소유|이혼|별거|동거)" + SI
            + "|(?:없을|있을|아닐|않을|다를|어려울|못할|원할|될|할)" + SI
            + "|(?:자|인|생|가구|가정|세대|농가|업체|기업)\\s*만(?=[\\s,)]|$)|(?:(?<!신청|지원|대상|참여|본)(?:자|인)|생|가구|가정|세대|농가|업체|기업)(?:은|는)(?=\\s|$)");
    /** 조건이지만 바로 뒤에 다른 말이 이어지는 말. 예: "가점 대상자 증빙서류", "사유에 해당하는 서류" */
    private static final Pattern OPEN_CONDITION = Pattern.compile("가점|가산점|해당\\s*(?:되는|하는|될|할)");
    /** 조건 뒤에 붙어도 조건만 적은 것으로 보는 말. 예: "방문신청시 필수지참", "해당자만 제출" */
    private static final Pattern AFTER_CONDITION = Pattern.compile("(?:\\s|[.,)\\]]|별도|필수|추가|필요|제출|첨부|지참|해당|생략|가능|서류|만|에|함)*+");
    /** 괄호 안에서 '시'로 끝나는 말. 예: "귀화 시", "장애인 가구로 신청 시" */
    private static final Pattern WHEN = Pattern.compile("[가-힣)]\\s+시\\s*[.]?$");
    private static final Pattern GROUP_ONLY = Pattern.compile("(?:[가-힣]{0,6}\\s*)?" + GROUP
            + "(?:\\s|가정|가구|세대|자녀|부부|본인|계층|농가|에\\s*한함|인\\s*경우|의\\s*경우|제출|필수|추가|해당자?|가점|대상자?|서류|수령|용|만|인|의)*+");
    private static final Pattern ANY_GROUP = Pattern.compile(GROUP);
    /** 조건이 서류가 아니라 서류에 담을 내용에 걸리는 말. 예: "(남자의 경우 병역사항 포함)" */
    private static final Pattern CONTENT = Pattern.compile("(?:포함|표기|기재|공개|표시|날인|서명|명시)\\s*[.]?$");
    private static final Pattern OPTIONAL = Pattern.compile("(?<![택중]\\s?)선택(?!\\s*(?:\\d|일|한|하나|하여|하신|된|적|해|과목|형))|필수\\s*(?:는\\s*)?아님|권장");
    private static final Pattern CHOICE = Pattern.compile("중\\s*(?:택\\s*)?(?:1|한\\s*(?:가지|개|부|종)|하나|일부|어느)(?!\\s*(?:인|명|사람|분|부모|요일))|택\\s*(?:1|일|하나)|1\\s*택");
    private static final Pattern ALTERNATIVE = Pattern.compile("또는|혹은|(?<![A-Za-z])or(?![A-Za-z])|대체|갈음");

    /** 신청인이 동의하면 담당 공무원이 확인하는 서류. '행정정보 공동이용 동의서'는 신청인이 내는 서류라 뺀다. */
    private static final Pattern SHARED_INFORMATION = Pattern.compile("행정\\s*정보\\s*(?:의\\s*)?공동\\s*이용(?![^,\\n○]{0,16}?동의\\s*\\(?\\s*서(?!\\s*(?:제출|작성|첨부)\\s*시))");
    private static final Pattern OFFICIAL_CHECK = Pattern.compile("공무원\\s*(?:이|의|용)?\\s*(?:직접\\s*)?(?:확인|조회)|담당자\\s*확인\\s*(?:가능\\s*)?서류|신청인\\s*미제출|미제출\\s*서류|제출\\s*불필요\\s*서류");
    /** 동의가 필요하다고만 하는 안내. 앞의 서류를 공무원이 확인한다는 말은 아니다. */
    private static final Pattern CONSENT_NEEDED = Pattern.compile("동의\\s*(?:가\\s*|서\\s*)?(?:필요|필수|첨부)\\s*[.)]?$");
    private static final Pattern NOT_NEEDED = Pattern.compile("불필요|필요\\s*없|불요|제출\\s*(?:하지|안\\s)|아님|불인정|불가\\s*[.)]?$|인정\\s*(?:불가|되지|하지|안)|제외|[서본증]\\s*[Xx×]\\s*$");
    private static final Pattern OPEN_ENDED = Pattern.compile("^\\s*(?:각?\\s*\\d\\s*부\\s*)?등(?![가-힣]*본|록|급)");

    private static final Pattern OPEN_ENDED_LIST = Pattern.compile("[가-힣)]\\s*등\\s*(?:각?\\s*\\d\\s*부|제출|[.])*\\s*$");

    private static final Pattern WITHIN = Pattern.compile("(?:(?:신청|접수|제출|공고|청구|모집\\s*시작|발급|발행)\\s*(?:서\\s*)?(?:일자?|월|일시)?\\s*(?:기준|로부터|부터|이전|직전|당시)?\\s*(?:으?로)?\\s*)?"
            + "(?:최근\\s*)?(?<!\\d)\\d{1,3}\\s*(?:일|주일?|개월|달|년)\\s*(?:이내|내|안)(?:에|의|로)?\\s*(?:발급|발행)?\\s*(?:받은|된|한)?\\s*(?:분|본|것|서류)?");
    private static final Pattern AFTER_NOTICE = Pattern.compile("(?:(?:신청|모집|접수|시험|면접)\\s*)?(?:공고|신청|접수|전입|계약|응시)\\s*일?\\s*(?:\\([^)]*\\)\\s*)?이후\\s*(?:에\\s*)?(?:발급|발행)\\s*(?:받은|된|한)?\\s*(?:분|본|것|서류)?"
            + "|(?:20)?\\d{2}\\s*[.]\\s*\\d{1,2}\\s*[.]\\s*\\d{1,2}\\s*[.]?\\s*(?:\\([^)]\\)\\s*)?이후\\s*(?:에\\s*)?(?:발급|발행)\\s*(?:받은|된|한)?\\s*(?:분|본|것|서류)?");
    private static final Pattern ISSUED = Pattern.compile("발급|발행|인정|유효");
    /** 발급이라는 말이 없는 '5년 이내'는 주소 이력이나 납부 기간일 때가 많다. */
    private static final Pattern YEARS = Pattern.compile("^(?:최근\\s*)?\\d+\\s*년");
    private static final Pattern RECENT_MONTHS = Pattern.compile("최근\\s*\\d{1,2}\\s*개월\\s*(?:분|간|치|이내|내)?");
    /** 기간이 서류 발급일이 아닌 다른 것에 걸리는 말. 예: "최근 5년 이내 주소변동 포함" */
    private static final Pattern OTHER_PERIOD = Pattern.compile("주소|변동|이력|거주|취득|혼인|졸업|출생|출산|수술|시술|퇴원|사망|수상|경력|촬영|\\d{4}\\s*년|월\\s*\\d+\\s*일");
    private static final Pattern EVERY_DOCUMENT = Pattern.compile("(?:모든|제출|구비|각종|첨부|증빙|발급|공통|필요)\\s*(?:제출\\s*|증빙\\s*)?서류|서류(?:는|만|도|의)|증명서는|모두");

    private static final Pattern COUNT = Pattern.compile("\\s*(?:각각?\\s*|총\\s*)?\\d+\\s*(?:부|통|매|장|건|종|개|권|식)(?:씩|이상)?[.]?(?=\\s*[(\\[]|$)");
    private static final Pattern LEADING_COUNT = Pattern.compile("^\\s*(?:각각?\\s*)?(?:\\d+\\s*(?:부|통|매)\\s*(?:씩\\s*)?)?[.,:\\-–]?\\s*");
    private static final Pattern OBJECT = Pattern.compile("(?<=[서증본류장원료])(?:을|를)\\s[^,]{0,25}(?:제출|지참|첨부|작성|업로드|준비)$");
    private static final Pattern TRAILING = Pattern.compile("(?:\\s|[.,:;·]|중|각각?|총|\\d+\\s*(?:부|통|매|장|건|종|개|권|식)(?:씩|이상)?|등|일체|(?:추가\\s*)?제출|첨부|지참|필수|필요|작성|제시|소지|구비|택\\s*1|1식)+$");
    /** 서류 이름 뒤에 이어진 제출 방법. 예: "학업계획서 작성하여 온라인 제출", "필수서류(학업계획서)를 지정된 형식으로 제출", "사업신청서 등 필요서류" */
    private static final Pattern INSTRUCTION = Pattern.compile("(?:(?<=[)\\]])(?:을|를)\\s|(?<=[서증본류장원료])\\s*작성\\s*(?:하여|해서?|후)\\s)[^,]{0,25}제출$|\\s등\\s*(?:필요|구비|제출|관련)\\s*서류(?:\\s*제출)?$|\\s중\\s*1\\s*택$");
    private static final Pattern ELSEWHERE = Pattern.compile("공고|참조|참고|문의|붙임|첨부\\s*파일|홈페이지|누리집|확인\\s*(?:하|바|해|요)|상이");
    private static final Pattern LINE_START = Pattern.compile("^[\\s☞※*○●ㅇ•·\\-]+");
    private static final Pattern NOTHING_TO_SUBMIT = Pattern.compile("별도의?\\s*(?:구비|제출)?\\s*서류(?:는|가)?\\s*없");
    private static final Pattern DOCUMENT_NOUN = Pattern.compile("[가-힣A-Za-z)\\s](?:서|증|증명|등본|초본|사본|원본|서류|자료|증빙|대장|통장|추천장|위임장|상장|표창장|임명장|청첩장|졸업장|소명장|장부|명부|학적부|생활기록부|건강기록부"
            + "|등록부|원부|기록부|일지|(?<![대발목투별])표|재무제표|처방전|영수증|내역|명세|수첩|카드|명단|도면|양식|서식|포트폴리오|인감|도장|여권|사진|사진첩|통지문|고지|설계도|위치도|지적도|배치도|명함|이력|전표|약관|정관|규약|규정|회칙|회의록|협약"
            + "|소견|에세이|기록지|증권|확인원|증명원|신청원|재직원|공문|실적|논문|필증|결과지|봉투|계획도|결의안|결정문|판결문|수료장|선언문|각서|체크리스트)$");
    private static final Pattern NOT_DOCUMENT = Pattern.compile("(?:에서|해서|하여서|부서|순서|면서|따라서|로서|독서|도서|(?<!확)인증|검증|보증|입증|실증|이내|이상|통장이|추후\\s*제출"
            + "|(?:구비|제출|필요|다음|아래|각종|시\\s*필요한|으로|에서|에|를|후)\\s*서류|^(?:(?:그|해당|아래|다음|위|상기|각종|각|제출|구비|필요한?|공통|신청|선택|필수|기본|대상별|유형별|에|에서|의)\\s*)+서류)$");
    /** 무엇을 내야 하는지 정하지 않은 말이지만, 조건과 함께 적었으면 알려 준다. 예: "추가서류(필요시)", "기타 해당 서류" */
    private static final Pattern FURTHER_DOCUMENT = Pattern.compile("^(?:기타|그\\s*외|그\\s*밖|추가|별도).*(?:서류|자료)$");
    private static final Pattern SENTENCE = Pattern.compile("(?:니다|세요|바람|바랍|요망|[가-힣]요|한다|된다|않음|없음|있음|했음|하기|확인|참고|참조|문의|가능|불가|상이)\\s*[.!]?$");

    private DocumentPhrases() {
    }

    static boolean hasCondition(String text) {
        return CONDITION.matcher(text).find() || OPEN_CONDITION.matcher(text).find();
    }

    static boolean namesGroup(String text) {
        return ANY_GROUP.matcher(text).find();
    }

    /** 조건만 적은 말인지. 예: "재학생", "해당자에 한함", "부모와 주소가 다를 경우", "방문신청시 필수지참" */
    static boolean isConditionOnly(String text) {
        String stripped = text.strip();
        return GROUP_ONLY.matcher(stripped).matches()
                || conditionBefore(stripped).filter(condition -> AFTER_CONDITION.matcher(stripped.substring(condition.length())).matches()).isPresent();
    }

    /** 서류 뒤 괄호에 적은 말이 조건인지. 서류에 담을 내용을 적은 것("남자의 경우 병역사항 포함")은 조건이 아니다. */
    static boolean isCondition(String detail) {
        return !CONTENT.matcher(detail).find() && (hasCondition(detail) || (WHEN.matcher(detail).find() && !DocumentLabels.isPlain(detail)) || GROUP_ONLY.matcher(detail.strip()).matches()
                || GROUP_ONLY.matcher(detail.substring(detail.lastIndexOf(',') + 1).strip()).matches());
    }

    /** 앞에서부터 조건이 끝나는 곳까지의 원문. 예: "부모와 주소가 다를 경우 부모의" → "부모와 주소가 다를 경우" */
    static Optional<String> conditionBefore(String text) {
        Brackets brackets = new Brackets(text);
        Matcher matcher = CONDITION.matcher(text);
        int end = -1;
        while (matcher.find()) {
            if (brackets.isOutside(matcher.start())) {
                end = matcher.end();
            }
        }
        for (Brackets.Span span : brackets.outermost()) {
            if (end >= 0 && text.substring(end, Math.max(end, span.start())).isBlank() && span.start() >= end) {
                end = span.end(); // "직접 신청할 수 없는 경우(조손가정 등)"
            }
        }
        return end < 0 ? Optional.empty() : Optional.of(text.substring(0, end).strip());
    }

    static boolean isOptional(String text) {
        return OPTIONAL.matcher(text).find();
    }

    static boolean isChoice(String text) {
        return CHOICE.matcher(text).find();
    }

    static boolean isAlternative(String text) {
        return ALTERNATIVE.matcher(text).find();
    }

    static String[] alternatives(String text) {
        return ALTERNATIVE.split(text);
    }

    static boolean isOfficialCheck(String text) {
        return (SHARED_INFORMATION.matcher(text).find() && !CONSENT_NEEDED.matcher(text.strip()).find()) || OFFICIAL_CHECK.matcher(text).find();
    }

    static boolean isNotNeeded(String text) {
        return NOT_NEEDED.matcher(text).find();
    }

    /** 이름 바로 뒤에 '등'이 있는지. 다른 서류도 있을 수 있다는 말이다. */
    static boolean isOpenEnded(String afterName) {
        return OPEN_ENDED.matcher(afterName).find();
    }

    /** 끝이 '등'인 목록인지. 예: "소득금액증명원, 급여명세서 등" */
    static boolean isOpenEndedList(String text) {
        return OPEN_ENDED_LIST.matcher(text).find();
    }

    /** 모든 제출 서류에 걸리는 말인지. 예: "모든 서류는 1개월 이내 발급분만 인정" */
    static boolean isAboutEveryDocument(String text) {
        return EVERY_DOCUMENT.matcher(text).find();
    }

    static boolean isSentence(String text) {
        return SENTENCE.matcher(text.strip()).find();
    }

    /**
     * 원문에 적힌 발급 유효기간. 예: "신청일 기준 3개월 이내 발급", "공고일 이후 발급분".
     * 날짜로 적은 것("2026년 1월 1일 이후 발급")은 기간으로 읽을 수 없어 넣지 않는다.
     */
    static Optional<String> validityIn(String text) {
        for (String part : text.split("[,，]")) {
            if (OTHER_PERIOD.matcher(part).find()) {
                continue;
            }
            Matcher within = WITHIN.matcher(part);
            if (within.find() && (ISSUED.matcher(part).find() || (within.group().strip().length() == part.strip().length() && !YEARS.matcher(part.strip()).find()))) {
                return Optional.of(within.group().strip());
            }
            Matcher after = AFTER_NOTICE.matcher(part);
            if (after.find()) {
                return Optional.of(after.group().strip());
            }
        }
        return Optional.empty();
    }

    /** 기간별 내역을 내는 서류의 기간. 예: "최근 3개월 월세 이체 내역" → "최근 3개월" */
    static Optional<String> recentMonthsIn(String text) {
        Matcher matcher = RECENT_MONTHS.matcher(text);
        return matcher.find() ? Optional.of(matcher.group().strip()) : Optional.empty();
    }

    /** 서류 이름으로 끝나는 말인지. 예: "사업계획서 1부", "임신확인서(또는 산모수첩)" */
    static boolean looksLikeDocument(String text) {
        String name = withoutTrailingWords(Brackets.removeFrom(text));
        if (name.length() < 2 || SENTENCE.matcher(name).find() || !DOCUMENT_NOUN.matcher(" " + name).find()) {
            return false;
        }
        return !NOT_DOCUMENT.matcher(name).find() || FURTHER_DOCUMENT.matcher(name).find();
    }

    /** 이름 뒤의 제출 방법을 뗀 나머지. */
    static String withoutInstruction(String text) {
        return INSTRUCTION.matcher(text.strip()).replaceFirst("").strip();
    }

    /** 따로 낼 서류가 없다고 적은 원문인지. 예: "별도의 구비서류는 없으며, …" */
    static boolean saysNothingToSubmit(String text) {
        return NOTHING_TO_SUBMIT.matcher(text).find();
    }

    /** 서류를 다른 곳에서 확인하라고 적은 줄들. 첨부파일 이름은 아니다. 예: "해당 사업 공고 참조", "자세한 내용은 붙임파일을 확인해주시기 바랍니다." */
    static Optional<String> elsewhere(String text) {
        String places = text == null ? "" : text.lines().map(line -> LINE_START.matcher(line).replaceFirst("").strip())
                .filter(line -> ELSEWHERE.matcher(line).find() && !AttachedForms.isFileName(line) && !line.startsWith("["))
                .distinct().collect(Collectors.joining(" / "));
        return places.isEmpty() ? Optional.empty() : Optional.of(cut(places, FoundDocuments.MAX_CONDITION_LENGTH));
    }

    /** 이름 뒤의 "각 1부"와 구두점을 뗀 나머지. */
    static String withoutCount(String afterName) {
        return LEADING_COUNT.matcher(afterName).replaceFirst("").strip();
    }

    /** max자를 넘으면 줄이고 '…'를 붙인다. 두 글자로 저장되는 글자(그림 문자)의 가운데는 자르지 않는다. */
    static String cut(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(max - 2)) ? max - 2 : max - 1;
        return text.substring(0, end) + "…";
    }

    /** "각 1부", "제출" 같은 끝말을 뗀 이름. */
    static String withoutTrailingWords(String text) {
        String name = OBJECT.matcher(text.strip()).replaceFirst("");
        return TRAILING.matcher(COUNT.matcher(name).replaceAll("")).replaceFirst("").strip();
    }
}
