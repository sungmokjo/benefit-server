package com.example.benefit.domain.comparison.service;

import com.example.benefit.domain.policy.entity.Policy;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 공고 원문에서 다른 지원과 함께 받는 것을 제한하는 문장을 찾는다. 예: "타 이용권 중복수혜 불가".
 * 공고에 적힌 말을 그대로 돌려줄 뿐, 어느 정책과 함께 받을 수 없는지는 판단하지 않는다.
 * 같은 지원을 두 번 받지 못한다는 문장("1인 1회, 중복지원 불가")과 함께 받을 수 있다는 문장은 찾지 않는다.
 */
final class DuplicateLimitSentences {

    static final int MAX_SENTENCES = 2;
    private static final int MAX_LENGTH = 120;
    /** 긴 문단을 자를 때 제한을 적은 부분 앞에 남기는 글자 수 */
    private static final int LEAD = 40;

    /** 줄 안에서 문장을 나누는 곳: 글머리 기호 앞, 빈칸 뒤의 "- ", "~다." 뒤 */
    private static final Pattern BREAK = Pattern.compile("(?=[○●◦❍□■▪▫•※★☆▶▷▸◆◇☞✓①-⑳])|(?<=[\\s.)])(?=[-–‐·ㆍ*] ?[가-힣(「])"
            + "|(?<=[다음함됨임]\\.)\\s*(?=[가-힣])");
    private static final Pattern HEADER = Pattern.compile("\\s*\\[([^\\[\\]]{2,20})]\\s*");
    /** 해당하면 지원받지 못하는 사람을 적는 칸. "타 장학금 수혜자"처럼 '제외'라는 말 없이 이름만 적힌다. */
    private static final Pattern EXCLUSION_HEADER = Pattern.compile("자격 제한|참여 제한 대상");
    private static final Pattern MARKS = Pattern.compile("^(?:[○●◦❍□■▪▫•※★☆▶▷▸◆◇☞✓①-⑳*·ㆍ\\-–‐\\s]|\\d{1,2}[.)]\\s)+");

    private static final String NO_LIMIT = "제한 ?[이은을]? ?(?:없|두지|하지 ?않)";
    /** 안 된다는 말. "제한 없음", "해당하지 않는"은 제한이 아니다. */
    private static final String DENIED = "(?:불가|금지|배제|제외|(?!" + NO_LIMIT + ")제한|안 ?(?:됨|되|돼|함)"
            + "|(?<!보지 ?)(?<!해당하지 ?)(?<!해당되지 ?)(?<!간주하지 ?)않|못 ?[받함하]|없[음는어습다으]|취소|환수|방지(?! ?대상에서 ?제외))";
    private static final String TWICE = "(?:중복|이중)(?:적|하여|해서|해|으로)? ?";
    private static final String BENEFIT = "(?:수[혜헤]|수급|수령|지원|지급|혜택|참여|선발|선정|사업|서비스|감면|할인|적용|보상|보장|이용|대출|청구|되|될|된)";

    /** 다른 지원을 가리키는 말. 이 말이 있으면 무엇과의 중복인지 알 수 있는 문장이다. */
    private static final Pattern OTHER_BENEFIT = Pattern.compile("(?<![가-힣])타 ?(?:기관|재단|장학|사업|지원|지자체|자치|지방|시|도(?!록)|군|구"
            + "|이용권|부처|외부|법|급여|할인|감면|보험|서비스|단체|제도|바우처|교육|프로그램|복지|수당|유사|공공|정책|민간)"
            + "|다른 ?(?!사람|가족|세대)|유사|국가(?!유공|대표|공인|기술|자격)|정부|교내|교외|외부"
            + "|(?:사업|장학금|장학생|장학|지원|지원금|급여|수당|바우처|이용권|보험|서비스|카드|제도|감면|할인|혜택|비|금)[과와][의는]? "
            + "|간 ?중복|(?:사업|장학금) ?중복|[「｢『]");
    private static final Pattern SCHOLARSHIP = Pattern.compile("재단|장학회|장학금|장학생|장학사업");

    /** "중복수혜 불가", "중복 지원 제외" */
    private static final Pattern LIMIT = Pattern.compile(TWICE + BENEFIT + gap(25) + DENIED + "|(?:중복|이중) ?(?:불가|금지|(?!" + NO_LIMIT + ")제한)");
    /** "정부 지원사업 중복 수혜자", "장학금을 중복 수혜하는 경우" */
    private static final Pattern RECEIVER = Pattern.compile(TWICE + "(?:수[혜헤]|수급|지원|수령|참여)[을를]? ?"
            + "(?:중인 ?|하는 ?|한 ?|받는 ?|받은 ?|에 ?해당(?:하는|되는) ?)?(?:자(?![가-힣])|경우|기업)");
    /** "감면 사유가 중복되는 경우 하나만 적용" */
    private static final Pattern ONLY_ONE = Pattern.compile("중복 ?(?:되|될|적용|해당|감면|시)[^\\n]{0,40}(?:하나|한 ?가지|1개|1가지|것)[만의]");
    /** "타 재단 장학금과 중복 신청 불가" */
    private static final Pattern APPLYING = Pattern.compile(TWICE + "(?:신청|접수|가입)" + gap(20) + DENIED);
    /** "타 장학금 중복될 경우 제한", "유사 성격의 지원과 중복 불가" */
    private static final Pattern WITH_OTHER = Pattern.compile("[과와]의? ?(?:중복|이중) ?[은이시]? ?" + DENIED
            + "|(?:유사|(?<![가-힣])타 ?|다른)[^\\n]{0,25}중복 ?" + DENIED);

    /** 사이에 낄 수 있는 글자. 이사·전학 조건("타 시군으로 전출하면 제외")과 함께 받을 수 있다는 말은 제한이 아니다. */
    private static final String NEAR = "(?:(?!전입|전출|전학|편입|주소|가능|" + NO_LIMIT + ")[^\\n])";
    private static final String OTHER_GIVER = "(?:(?:(?<![가-힣])타|다른) ?(?:기관|재단|장학(?!금)|사업|지자체|자치|지방|시·?도|시·?군|부처|법|단체|제도|바우처"
            + "|공공|민간)|(?:유사|동일·유사)한? ?(?:성격|목적|내용|사유|종류|사업|지원|급여|서비스|혜택|수당)|동일한? ?(?:성격|목적|사유|종류))";
    /** 다른 지원을 받는 사람. "타 기관 장학금 수혜자", "다른 법령에 따라 지원을 받은 경우" */
    private static final String RECEIVING_OTHER = "(?:" + OTHER_GIVER + NEAR + "{0,45}?(?:지원|급여|수당|장학금|혜택|사업|서비스|보조금|학자금|학비)"
            + "|(?:(?<![가-힣])타|다른) ?(?:장학금|지원금|학자금))" + NEAR + "{0,30}?(?:받|수[혜헤]|수급|수령|참여|이용)";
    private static final Pattern EXCLUDED = Pattern.compile(RECEIVING_OTHER + NEAR + "{0,30}?" + DENIED);
    private static final Pattern LISTED = Pattern.compile(RECEIVING_OTHER + NEAR + "{0,15}?(?:자(?!도)|학생|경우|중|이력)");

    /** 같은 지원을 두 번 받는 것을 막는 문장에 나오는 말 */
    private static final Pattern SAME_BENEFIT = Pattern.compile("1인 ?1|1인당|동일한? ?(?:인|세대|가구|농|장소|품목|대상|시설|업체|수상|학년|강좌|실적)|해당 ?학년"
            + "|(?:1|한) ?(?:회|번|차례|가지|개|대|건|곳|명)(?:만|에 한| ?지원| ?신청)|가구당|세대당|생애|기 ?(?:지원|수혜|수급|선정)|과거|이미|부부|(?<!한)부모|형제"
            + "|신청자|개인별|분야|유형별|겸직|전년도|\\d ?년 ?(?:이내|간|동안)|[상하]반기");
    private static final Pattern ALLOWED = Pattern.compile("(?:중복|이중)[^\\n]{0,12}(?<!불 ?)가능");
    private static final Pattern NOT_ABOUT = Pattern.compile("해당 ?(?:사항)? ?없음|(?:상관|관계) ?없이[^\\n]{0,8}중복");

    private DuplicateLimitSentences() {
    }

    /** 정책의 지원 대상·선정 기준·지원 내용·신청 방법에서 찾는다. */
    static List<String> find(Policy policy) {
        return find(policy.getTargetText(), policy.getSelectionCriteria(), policy.getSupportContent(), policy.getApplyMethodText());
    }

    /**
     * 무엇과의 중복인지 적힌 문장을 나온 순서대로 {@value #MAX_SENTENCES}개까지. 그런 문장이 없으면 "중복지원 불가"처럼
     * 무엇과의 중복인지 적히지 않은 첫 문장. 없으면 빈 목록.
     */
    static List<String> find(String... texts) {
        List<String> specific = new ArrayList<>();
        List<String> unclear = new ArrayList<>();
        for (String text : texts) {
            if (text == null) {
                continue;
            }
            boolean exclusions = false;
            for (String line : text.split("\\R")) {
                Matcher header = HEADER.matcher(line);
                if (header.matches()) {
                    exclusions = EXCLUSION_HEADER.matcher(header.group(1)).matches();
                    continue;
                }
                for (String part : BREAK.split(line)) {
                    String sentence = MARKS.matcher(part.replaceAll("\\s+", " ")).replaceFirst("").strip();
                    Limit limit = limitIn(sentence, exclusions);
                    if (limit != null) {
                        addNew(limit.namesOther() ? specific : unclear, cut(sentence, limit));
                    }
                }
            }
        }
        return specific.isEmpty() ? unclear.stream().limit(1).toList() : specific.stream().limit(MAX_SENTENCES).toList();
    }

    /** 문장에서 제한을 적은 자리. 없으면 null */
    private static Limit limitIn(String sentence, boolean exclusions) {
        if (sentence.isEmpty() || NOT_ABOUT.matcher(sentence).find()) {
            return null;
        }
        boolean namesOther = OTHER_BENEFIT.matcher(sentence).find();
        boolean sameBenefit = SAME_BENEFIT.matcher(sentence).find();
        boolean allowed = ALLOWED.matcher(sentence).find();

        if (namesOther || !sameBenefit) {
            Limit limit = first(sentence, namesOther, LIMIT, ONLY_ONE, allowed ? null : RECEIVER);
            if (limit != null) {
                return limit;
            }
        }
        // 신청이 겹치면 안 된다는 말은 다른 지원이나 장학금과의 이야기일 때만 본다. "분야별 중복신청 불가"는 같은 지원 이야기다
        boolean aboutOther = namesOther || !sameBenefit && SCHOLARSHIP.matcher(sentence).find();
        return first(sentence, true, aboutOther ? APPLYING : null, WITH_OTHER, EXCLUDED, exclusions ? LISTED : null);
    }

    /** 앞에 적은 모양부터 찾는다. null은 건너뛴다. */
    private static Limit first(String sentence, boolean namesOther, Pattern... patterns) {
        for (Pattern pattern : patterns) {
            Matcher matcher = pattern == null ? null : pattern.matcher(sentence);
            if (matcher != null && matcher.find()) {
                return new Limit(matcher.start(), matcher.end(), namesOther);
            }
        }
        return null;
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

    /** 띄어쓰기와 기호만 다른 문장은 하나로 본다. */
    private static void addNew(List<String> sentences, String sentence) {
        if (sentences.stream().noneMatch(found -> letters(found).equals(letters(sentence)))) {
            sentences.add(sentence);
        }
    }

    private static String letters(String sentence) {
        return sentence.replaceAll("[^가-힣A-Za-z0-9]", "");
    }

    /** 사이에 낄 수 있는 글자. "중복수혜 가능", "중복지원(단독 신청 불가)", "중복수혜 제한 없음"은 제한이 아니다. */
    private static String gap(int max) {
        return "(?:(?!가능|단독|" + NO_LIMIT + ")[^\\n]){0," + max + "}?";
    }

    /**
     * 문장에서 제한을 적은 자리.
     *
     * @param namesOther 무엇과의 중복인지 적혀 있으면 true
     */
    private record Limit(int start, int end, boolean namesOther) {
    }
}
