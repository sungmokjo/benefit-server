package com.example.benefit.domain.comparison.service;

import com.example.benefit.domain.policy.entity.Policy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 공고 원문에서 다른 지원과 함께 받는 것을 제한하는 문장을 찾는다. 예: "타 이용권 중복수혜 불가".
 * 공고에 적힌 말을 그대로 돌려줄 뿐, 어느 정책과 함께 받을 수 없는지는 판단하지 않는다.
 * 같은 지원을 두 번 받지 못한다는 문장("1인 1회, 중복지원 불가")과 함께 받을 수 있다는 문장은 찾지 않는다.
 */
final class DuplicateLimitSentences {

    static final int MAX_SENTENCES = 2;
    private static final int MAX_LENGTH = 120;
    /** 제목과 그 아래 조건을 이어 줄 때의 길이 */
    private static final int MAX_ITEMS_LENGTH = 200;
    /** 긴 문단을 자를 때 제한을 적은 부분 앞에 남기는 글자 수 */
    private static final int LEAD = 40;

    /** 해당하면 지원받지 못하는 사람을 적는 칸. "타 장학금 수혜자"처럼 '제외'라는 말 없이 이름만 적힌다. */
    private static final Set<String> EXCLUSION_FIELDS = Set.of("자격 제한", "참여 제한 대상");
    private static final String GRANT = "(?:지원|지급|신청|선발|선정|참여|이용|수혜|사업|가입|발급|보조|융자|자격|공통)";
    private static final String EXCLUSION = GRANT + "{0,2} ?(?:제외|제한|불가) ?(?:대상자|대상|자|사항|조건|기준|사유|요건)?";
    /** 공고가 직접 쓴 같은 뜻의 제목. "○ 제외대상", "※ 지원제외", "선정기준(신청제한)" */
    private static final Pattern EXCLUSION_HEADING = Pattern.compile("[(<【]?" + EXCLUSION + "[)>】]?(?:은|는)? ?[::]?"
            + "|[가-힣 ]{0,10}\\(" + EXCLUSION + "\\) ?[::]?"
            + "|(?:아래|다음)[^\\n]{0,10}(?:대상|경우|자)[은는]? ?(?:" + GRANT + " ?)?(?:대상에서 ?)?(?:제외|불가) ?[::]?");
    /** 제목과 내용을 한 줄에 쓴 것. "지원제외 대상 : 타 법령으로 지원받는 자" */
    private static final Pattern EXCLUSION_INLINE = Pattern.compile("[(<【]?" + EXCLUSION + "[)>】]? ?[::]");
    /** 아래에 조건을 늘어놓는 제목. "중복수혜불가 조건" */
    private static final Pattern LIMIT_HEADING = Pattern.compile("[^\\n]{0,20}(?:중복|이중)[^\\n]{0,8}(?:불가|제한|금지|제외|배제) ?"
            + "(?:(?:조건|기준|사항|대상자|대상|목록|사유|사업) ?[::]?|[::])");
    /** 바로 앞 제한의 예외. "단, 국가장학금은 중복수혜 가능", "※ 예외 : …" */
    private static final Pattern EXCEPTION = Pattern.compile("^\\(?(?:예외 ?[::]"
            + "|(?:단(?:,| )|다만|예외)[^\\n]{0,200}(?:가능|예외|허용|인정|중복|차액|지급|지원|한함|한하|한도))");

    /** "현금지원", "지원금지급"에도 '금지'가 들어 있다. */
    private static final String BANNED = "금지(?!원|급|불)";
    private static final String STRONG = "불가|" + BANNED + "|배제|제외|제한|취소|환수";
    /** 제한이 아니라는 말이나 서류·절차 이야기. "제한 없음", "제외되지 않음", "수혜 여부와 관계없이", "중복지원방지 동의서" */
    private static final String NO_LIMIT = "(?:(?:" + STRONG + ") ?(?:조건|사유|규정|대상|사항|기준)?(?:[이은는을도]| 등[이은]?)? ?(?:별도로 ?|따로 ?)?"
            + "(?:없|두지 ?않|하지 ?(?:않|아니)|되지 ?(?:않|아니)|아님|아니)"
            + "|(?:상관|관계|불이익|문제)[이은]? ?없|무관|따지지|묻지"
            + "|방지 ?(?:대상에서 ?제외|동의|서약|확약|확인서|각서)|(?:제한|제외) ?대상에 ?해당하는 ?지)";
    /** 안 된다는 말. "해당하지 않는"은 제한이 아니다. */
    private static final String DENIED = "(?!" + NO_LIMIT + ")(?:" + STRONG + "|안 ?(?:됨|되|돼|함)"
            + "|(?<!보지 ?)(?<!해당하지 ?)(?<!해당되지 ?)(?<!간주하지 ?)않|못 ?[받함하]|없[음는어습다으]|방지)";
    private static final String TWICE = "(?:중복|이중)(?:적|하여|해서|해|으로)? ?";
    /** "중복되지 않는"은 서로 겹치지 않는다는 조건이라 뺀다. */
    private static final String BENEFIT = "(?:수[혜헤]|수급|수령|지원|지급|혜택|참여|선발|선정|사업|서비스|감면|할인|적용|보상|보장|이용|대출|청구"
            + "|되(?!지 ?(?:않|아니))|될|된)";
    private static final String AID = "(?:사업|장학금|장학생|장학|지원|지원금|급여|수당|바우처|이용권|보험|서비스|카드|제도|감면|할인|혜택|비|금)";
    private static final String OTHER = "다른(?! ?(?:사람|가족|세대))";

    /** 다른 지원을 가리키는 말. 이 말이 있으면 무엇과의 중복인지 알 수 있는 문장이다. */
    private static final Pattern OTHER_BENEFIT = Pattern.compile("(?<![가-힣])타 ?(?:기관|재단|장학|사업|지원|지자체|자치|지방|시|도(?!록)|군|구"
            + "|이용권|부처|외부|법|급여|할인|감면|보험|서비스|단체|제도|바우처|교육|프로그램|복지|수당|유사|공공|정책|민간|교외|교내)"
            + "|" + OTHER + "|유사|국가(?!유공|대표|공인|기술|자격)|정부|중앙부처|교내|교외|외부"
            + "|" + AID + "(?:\\([^()\\n]{1,30}\\))?(?: ?등)?[과와][의는]? "
            + "|(?:불가|" + BANNED + "|제한|제외) ?[::] ?[가-힣(]"
            + "|(?<!(?:본|동|해당|이) ?(?:지원)? ?)(?:사업|장학금|자금|지원금|수당|급여|바우처)(?:\\([^()\\n]{1,30}\\))? ?기 ?(?:지원|수혜|수급|선정|참여)"
            + "|간 ?중복|(?:사업|장학금) ?중복|[「｢『]");
    private static final Pattern SCHOLARSHIP = Pattern.compile("재단|장학회|장학금|장학생|장학사업");

    /** "중복수혜 불가", "중복 지원 제외" */
    private static final Pattern LIMIT = Pattern.compile(TWICE + BENEFIT + gap(25) + DENIED + "|(?:중복|이중) ?(?!" + NO_LIMIT + ")(?:불가|" + BANNED + "|제한)");
    /** "정부 지원사업 중복 수혜자", "장학금을 중복 수혜하는 경우" */
    private static final Pattern RECEIVER = Pattern.compile(TWICE + "(?:수[혜헤]|수급|지원|수령|참여)[을를]? ?"
            + "(?:중인 ?|하는 ?|한 ?|받는 ?|받은 ?|에 ?해당(?:하는|되는) ?)?(?:자(?![가-힣])|경우|기업)");
    /** "감면 사유가 중복되는 경우 하나만 적용" */
    private static final Pattern ONLY_ONE = Pattern.compile("중복 ?(?:되|될|적용|해당|감면|시)[^\\n]{0,40}(?:하나|한 ?가지|1개|1가지|것)[만의]");
    /** "타 재단 장학금과 중복 신청 불가" */
    private static final Pattern APPLYING = Pattern.compile(TWICE + "(?:신청|접수|가입|제출)" + gap(20) + DENIED);
    /** "타 장학금 중복될 경우 제한", "유사 성격의 지원과 중복 불가" */
    private static final Pattern WITH_OTHER = Pattern.compile("[과와]의? ?(?:중복|이중) ?[은이시]? ?" + DENIED
            + "|(?:유사|(?<![가-힣])타 ?|" + OTHER + ")[^\\n]{0,25}중복 ?" + DENIED);

    /** 사이에 낄 수 있는 글자. 이사·전학 조건("타 시군으로 전출하면 제외")과 함께 받을 수 있다는 말은 제한이 아니다. */
    private static final String NEAR = "(?:(?!전입|전출|전학|편입|주소|가능|" + NO_LIMIT + ")[^\\n])";
    private static final String ANOTHER = "(?:(?<![가-힣])타|" + OTHER + ") ?";
    private static final String KIND = "(?:장학금|지원금|학자금|보조금|사업|서비스|수당|급여|바우처|프로그램|일자리|혜택|제도)";
    /** 다른 지원을 받는 사람. "타 기관 장학금 수혜자", "다른 법령에 따라 지원을 받은 경우", "유사사업 참여자" */
    private static final String RECEIVING_OTHER = "(?:(?:" + ANOTHER + "(?:기관|재단|장학(?!금)|외부|교외|지자체|자치|지방|시·?도|시·?군|부처|법|단체|제도"
            + "|바우처|공공|민간)|(?:유사|동일·유사)한? ?(?:성격|목적|내용|사유|종류)|동일한? ?(?:성격|목적|사유|종류))"
            + NEAR + "{0,45}?(?:지원|급여|수당|장학금|혜택|사업|서비스|보조금|학자금|학비)"
            + "|" + ANOTHER + "(?:[가-힣]{0,6} ?)?(?:" + KIND + "|지원(?!자))"
            + "|유사(?:한|하거나)? ?(?:[가-힣·]{0,12} ?)?" + KIND + "(?:" + NEAR + "{0,45}?(?:지원|장학금|급여|수당))??)"
            + NEAR + "{0,30}?(?:받|수[혜헤]|수급|수령|참여|이용|대상(?=자(?!로)))";
    private static final Pattern EXCLUDED = Pattern.compile(RECEIVING_OTHER + NEAR + "{0,30}?" + DENIED);

    private static final String PERSON = "(?:자(?!도|격|료|부담|치|체|금|산|동)|학생(?!도)|경우|기업|업체|가구|사람"
            + "|중(?= ?(?:인|이거나|또는|[,)]|$))|이력|사실|때|시(?![가-힣]))";
    private static final String NOT_ALLOWED_AFTER = "(?![^\\n(]{0,20}(?:(?<!불 ?)가능|" + NO_LIMIT + "))";
    /** 제한 대상 칸에서는 안 된다는 말이 없어도 된다. */
    private static final Pattern LISTED = Pattern.compile(RECEIVING_OTHER + NEAR + "{0,15}?" + PERSON + NOT_ALLOWED_AFTER);
    /** 제한 대상 칸의 "장학금 중복수혜", "장학금을 중복으로 받은 사실이 발견된 때" */
    private static final Pattern LISTED_TWICE = Pattern.compile(TWICE + "(?:수[혜헤]|수급|수령|지원|받[은는])(?! ?방지)" + NOT_ALLOWED_AFTER);

    private static final String NAMED_AID = "(?:장학금|수당|지원금|보조금|바우처|이용권|연금|급여)";
    /** 이름을 바로 적은 지원을 받는 사람. "국가장학금을 받은 자", "에너지 바우처 지원대상자", "'K원전 장학금' 수혜자" */
    private static final String RECEIVING_NAMED = "(?:['‘「『](?<quoted>[^'‘’「」『』\\n]{2,50}?" + NAMED_AID + ")['’」』]"
            + "|(?:(?<before>[가-힣A-Za-z0-9·]{2,20}) )?(?<name>[가-힣A-Za-z0-9·]{0,20}?)(?<aid>" + NAMED_AID + "))"
            + "(?:\\([^()\\n]{1,30}\\))?(?:(?: ?등|[/,·]| 및| 또는)[가-힣 ]{0,15}?" + NAMED_AID + ")?(?: ?등)?[을를의]? ?"
            + "(?:기 ?)?(?:지원 ?)?(?:받(?:은|는|고 ?있|았|을)|수[혜헤]|수급|수령|대상)";
    /** 받는 사람과 안 된다는 말 사이. 괄호 안에서 빼는 사람("수급자(시설 입소자 제외)")이나 빼는 금액·기간 이야기는 건너뛰지 않는다. */
    private static final String NAMED_NEAR = "(?:(?!전입|전출|가능|포기|자격|요건|부담|금액|제외하고|기간[은는을]? ?제외|" + NO_LIMIT + ")[^\\n()*※]"
            + "|\\((?:(?!제외|불가)[^()\\n]){1,30}\\))";
    private static final String NAMED_PERSON = "(?:(?!자 ?중 )" + NAMED_NEAR + "){0,12}?" + PERSON;
    private static final Pattern NAMED_EXCLUDED = Pattern.compile(RECEIVING_NAMED + NAMED_PERSON + "(?! ?중(?! ?인))" + NAMED_NEAR
            + "{0,25}?(?:불가|" + BANNED + "|배제|제외|제한|할 수 없|받을 수 없|안 ?됨)");
    private static final Pattern NAMED_LISTED = Pattern.compile(RECEIVING_NAMED + NAMED_PERSON + NOT_ALLOWED_AFTER);
    /** 다른 지원의 이름이 아닌 말. 기초생활보장 급여(주거급여 빼고)는 지원보다 형편을 가리키는 말로 쓰여서 뺀다. */
    private static final Pattern NO_NAME = Pattern.compile("기존|기|본|동|동일|해당|당|당해|이|위|같은|우리|재단|장학회|본재단|이전|최근|매월|월|직전|학기|신규|재학"
            + "|(?:기초|맞춤형)?(?:생계|의료|교육|기초생활|시설|보장)"
            + "|.*(?:은|는|을|를|한|된|및|또는|등|의|에|로|서|년|년도|회|차)");
    /** 지원 이름 앞에 띄어 쓴 주는 곳. "충북인재양성재단 장학금" */
    private static final Pattern GIVER = Pattern.compile(".{2,}(?:시|도|군|구|부|처|청|국|재단|장학회|공단|공사|은행|대학교?|기금)|기관|.*단체|학교|.*법인|.*전액");
    private static final Set<String> NAMED_BY_BEFORE = Set.of("바우처", "이용권");

    /** 같은 지원을 두 번 받는 것을 막는 문장이나, 이 지원 안의 항목끼리의 이야기에 나오는 말 */
    private static final Pattern SAME_BENEFIT = Pattern.compile("1인 ?1|1인당|동일한? ?(?:인|세대|가구|농|장소|품목|대상|시설|업체|수상|학년|강좌|실적)|해당 ?학년"
            + "|(?:1|한) ?(?:회|번|차례|가지|개|대|건|곳|명)(?:만|에 한| ?지원| ?신청)|가구당|세대당|생애|기 ?(?:지원|수혜|수급|선정)|과거|이미|부부|(?<!한)부모|형제"
            + "|신청자|개인별|분야|(?:유형|항목|수당)별|겸직|전년도|\\d ?년 ?(?:이내|간|동안)|[상하]반기|가산점|가점|우대 ?금리");
    private static final Pattern ALLOWED = Pattern.compile("(?:중복|이중)[^\\n]{0,12}(?<!불 ?)가능");
    private static final Pattern NOT_ABOUT = Pattern.compile("해당 ?(?:사항)? ?없음|(?:상관|관계) ?없이[^\\n]{0,8}중복");
    /** "타 장학금을 받지 않는 학생 우선 선발"은 제한이 아니다. 안 된다고 분명히 쓴 말이 함께 있으면 제한이다. */
    private static final Pattern PREFERRED = Pattern.compile("(?:않|없|미수[혜급])[^\\n]{0,20}(?:우선|우대)"
            + "|(?:우선|우대) ?(?:선발|선정|고려|대상|순위)|가점|가산");
    private static final Pattern STRONGLY_DENIED = Pattern.compile("(?!" + NO_LIMIT + ")(?:" + STRONG + "|안 ?(?:됨|되|돼|함))");

    private DuplicateLimitSentences() {
    }

    /** 정책의 지원 대상·선정 기준·지원 내용·신청 방법에서 찾는다. */
    static List<String> find(Policy policy) {
        List<String> own = Stream.of(policy.getName(), policy.getOrganization()).filter(Objects::nonNull).toList();
        return findFor(own, policy.getTargetText(), policy.getSelectionCriteria(), policy.getSupportContent(), policy.getApplyMethodText());
    }

    static List<String> find(String... texts) {
        return findFor(List.of(), texts);
    }

    /**
     * {@value #MAX_SENTENCES}개까지. 무엇과의 중복인지 적힌 문장을 나온 순서대로 먼저, 그런 문장이 없으면 "중복지원 불가"처럼
     * 무엇과의 중복인지 적히지 않은 첫 문장. 자리가 남으면 "실업급여 수급자 제외"처럼 지원 이름만 적은 문장. 없으면 빈 목록.
     *
     * @param own 이 정책과 기관의 이름. 이 지원을 이미 받은 사람을 빼는 문장을 다른 지원과의 제한으로 보지 않으려고 쓴다.
     */
    static List<String> findFor(List<String> own, String... texts) {
        List<String> specific = new ArrayList<>();
        List<String> named = new ArrayList<>();
        List<String> unclear = new ArrayList<>();
        for (String text : texts) {
            List<NoticePiece> pieces = NoticePiece.split(text);
            int exclusionEnd = 0;
            for (int i = 0; i < pieces.size(); i++) {
                String sentence = pieces.get(i).text();
                if (LIMIT_HEADING.matcher(sentence).matches()) {
                    int end = NoticePiece.endOfItems(pieces, i);
                    // 글머리 기호 없이 이어진 줄은 제목 아래 조건이 아니라 나란한 조건일 수 있어 붙이지 않는다
                    if (end > i + 1 && (pieces.get(i).marked() || pieces.get(i + 1).marked())) {
                        exclusionEnd = Math.max(exclusionEnd, end);
                        i = addWithItems(specific, pieces, i, end);
                        continue;
                    }
                    if (!OTHER_BENEFIT.matcher(sentence).find()) {
                        continue;
                    }
                }
                if (EXCLUSION_HEADING.matcher(sentence).matches()) {
                    exclusionEnd = Math.max(exclusionEnd, NoticePiece.endOfItems(pieces, i));
                    continue;
                }
                boolean exclusions = i < exclusionEnd || EXCLUSION_FIELDS.contains(pieces.get(i).field())
                        || EXCLUSION_INLINE.matcher(sentence).lookingAt();
                Limit limit = limitIn(sentence, exclusions, own);
                if (limit == null) {
                    continue;
                }
                String found = cut(sentence, limit);
                if (i + 1 < pieces.size() && EXCEPTION.matcher(pieces.get(i + 1).text()).find()) {
                    i++;
                    found += " " + shorten(pieces.get(i).text(), MAX_LENGTH);
                }
                addNew(limit.kind() == Kind.OTHER ? specific : limit.kind() == Kind.NAMED ? named : unclear, found);
            }
        }
        Stream<String> first = specific.isEmpty() ? unclear.stream().limit(1) : specific.stream();
        return Stream.concat(first, named.stream()).limit(MAX_SENTENCES).toList();
    }

    /** 제목 뒤에 아래 항목을 이어 넣고, 넣은 마지막 항목의 자리를 준다. */
    private static int addWithItems(List<String> sentences, List<NoticePiece> pieces, int title, int end) {
        StringBuilder joined = new StringBuilder(pieces.get(title).text().replaceFirst("\\s*[::]$", "")).append(": ");
        int last = title + 1;
        joined.append(shorten(pieces.get(last).text(), MAX_ITEMS_LENGTH - joined.length()));
        while (last + 1 < end && joined.length() + pieces.get(last + 1).text().length() + 3 <= MAX_ITEMS_LENGTH) {
            last++;
            joined.append(" · ").append(pieces.get(last).text());
        }
        if (last + 1 < end && joined.charAt(joined.length() - 1) != '…') {
            joined.append(" …");
        }
        addNew(sentences, joined.toString());
        return last;
    }

    /** 문장에서 제한을 적은 자리. 없으면 null */
    private static Limit limitIn(String sentence, boolean exclusions, List<String> own) {
        if (NOT_ABOUT.matcher(sentence).find()
                || PREFERRED.matcher(sentence).find() && !STRONGLY_DENIED.matcher(sentence).find()) {
            return null;
        }
        boolean namesOther = OTHER_BENEFIT.matcher(sentence).find();
        boolean sameBenefit = SAME_BENEFIT.matcher(sentence).find();
        boolean allowed = ALLOWED.matcher(sentence).find();

        if (namesOther || !sameBenefit) {
            Limit limit = first(sentence, namesOther ? Kind.OTHER : Kind.UNCLEAR, LIMIT, ONLY_ONE, allowed ? null : RECEIVER);
            if (limit != null) {
                return limit;
            }
        }
        // 신청이 겹치면 안 된다는 말은 다른 지원이나 장학금과의 이야기일 때만 본다. "분야별 중복신청 불가"는 같은 지원 이야기다
        boolean aboutOther = namesOther || !sameBenefit && SCHOLARSHIP.matcher(sentence).find();
        Limit limit = first(sentence, Kind.OTHER, aboutOther ? APPLYING : null, WITH_OTHER, EXCLUDED, exclusions ? LISTED : null,
                exclusions && aboutOther ? LISTED_TWICE : null);
        if (limit == null) {
            limit = named(sentence, NAMED_EXCLUDED, own);
        }
        return limit == null && exclusions ? named(sentence, NAMED_LISTED, own) : limit;
    }

    /** 앞에 적은 모양부터 찾는다. null은 건너뛴다. */
    private static Limit first(String sentence, Kind kind, Pattern... patterns) {
        for (Pattern pattern : patterns) {
            Matcher matcher = pattern == null ? null : pattern.matcher(sentence);
            if (matcher != null && matcher.find()) {
                return new Limit(matcher.start(), matcher.end(), kind);
            }
        }
        return null;
    }

    /** 이름을 바로 적은 다른 지원을 받는 사람을 빼는 자리. 이 정책이나 이 기관의 지원이면 찾지 않는다. */
    private static Limit named(String sentence, Pattern pattern, List<String> own) {
        Matcher matcher = pattern.matcher(sentence);
        int from = 0;
        while (matcher.find(from)) {
            String quoted = matcher.group("quoted");
            if (quoted == null ? isOther(matcher.group("before"), matcher.group("name"), matcher.group("aid"), own)
                    : own.stream().noneMatch(mine -> letters(mine).contains(letters(quoted)))) {
                return new Limit(matcher.start(), matcher.end(), Kind.NAMED);
            }
            from = quoted == null ? matcher.end("aid") : matcher.end("quoted");
        }
        return null;
    }

    private static boolean isOther(String before, String name, String aid, List<String> own) {
        String giver = before == null ? "" : before.replaceFirst("(?:으로부터|로부터|에서)$", "");
        if (!GIVER.matcher(giver).matches() && !(name.isEmpty() && NAMED_BY_BEFORE.contains(aid))) {
            giver = "";
        }
        String title = name.isEmpty() ? giver : name.substring(name.lastIndexOf('·') + 1);
        if (title.isEmpty() || NO_NAME.matcher(title).matches()) {
            return false;
        }
        String full = letters(name.isEmpty() ? giver + aid : giver + name + aid);
        return own.stream().noneMatch(mine -> letters(mine).contains(full)
                || !title.equals("국가") && withoutType(mine).contains(withoutType(title)));
    }

    /** 긴 문단이면 제한을 적은 자리 앞뒤만 낱말 단위로 남긴다. */
    private static String cut(String sentence, Limit limit) {
        if (sentence.length() <= MAX_LENGTH) {
            return sentence;
        }
        int start = Math.max(0, limit.start() - LEAD);
        if (start > 0) {
            int space = sentence.indexOf(' ', start);
            start = space >= 0 && space < limit.start() ? space + 1 : limit.start();
        }
        int end = Math.min(sentence.length(), Math.max(limit.end(), start + MAX_LENGTH));
        if (end < sentence.length()) {
            int space = sentence.lastIndexOf(' ', end);
            end = space >= limit.end() ? space : limit.end();
        }
        return (start > 0 ? "…" : "") + sentence.substring(start, end).strip() + (end < sentence.length() ? "…" : "");
    }

    private static String shorten(String sentence, int max) {
        return sentence.length() <= max ? sentence : cut(sentence, new Limit(0, max - 20, Kind.OTHER));
    }

    /** 띄어쓰기와 기호만 다른 문장은 하나로 본다. */
    private static void addNew(List<String> sentences, String sentence) {
        if (sentences.stream().noneMatch(found -> letters(found).equals(letters(sentence)))) {
            sentences.add(sentence);
        }
    }

    /** "재단법인 우양"과 "우양재단"을 같은 이름으로 본다. */
    private static String withoutType(String name) {
        return letters(name).replaceAll("재단법인|사단법인|재단", "");
    }

    private static String letters(String sentence) {
        return sentence.replaceAll("[^가-힣A-Za-z0-9]", "");
    }

    /** 사이에 낄 수 있는 글자. "중복수혜 가능", "중복지원(단독 신청 불가)", "중복수혜 제한 없음"은 제한이 아니다. */
    private static String gap(int max) {
        return "(?:(?!가능|단독|" + NO_LIMIT + ")[^\\n]){0," + max + "}?";
    }

    private enum Kind {
        /** 무엇과의 중복인지 적었거나 다른 지원을 받는 사람을 빼는 문장 */
        OTHER,
        /** 중복이라는 말 없이 지원 이름만 적은 문장 */
        NAMED,
        /** 무엇과의 중복인지 적지 않은 문장 */
        UNCLEAR
    }

    /** 문장에서 제한을 적은 자리 */
    private record Limit(int start, int end, Kind kind) {
    }
}
