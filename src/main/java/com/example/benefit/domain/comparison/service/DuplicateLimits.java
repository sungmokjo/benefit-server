package com.example.benefit.domain.comparison.service;

import com.example.benefit.common.text.AidNicknames;
import com.example.benefit.domain.comparison.service.DuplicateLimitSentences.LimitSentence;
import com.example.benefit.domain.policy.entity.Policy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 회원이 받고 있거나 신청한 정책과 함께 받지 못할 수 있는 정책을 찾는다. 운영자가 등록한 관계가 있으면 그것을 따르고,
 * 없으면 두 공고 가운데 한쪽의 중복 제한 문장({@link DuplicateLimitSentences})이 다른 쪽을 가리키는지 본다.
 * 함께 받을 수 없다고 단정하지 않는다: 문장을 근거로 '확인 필요'를 알릴 때만 쓴다.
 * 문장이 다른 쪽을 가리킨다고 보는 경우:
 * <ul>
 *     <li>다른 쪽 정책의 이름이 문장에 나온다.</li>
 *     <li>문장이 적은 지원의 종류({@link AidKind})가 다른 쪽의 종류와 같다. "타 장학금 중복 불가"와 다른 장학금</li>
 *     <li>"중복지원 불가", "유사사업 참여자 제외"처럼 종류를 적지 않았고, 두 정책이 같은 종류다.</li>
 * </ul>
 */
public final class DuplicateLimits {

    /** 받고 있거나 신청한 정책이 없을 때 */
    public static final DuplicateLimits NONE = new DuplicateLimits(List.of(), Set.of(), Set.of());

    /** 한 지원을 이름으로 적은 말. "여성장애인 출산비용 지원사업의 중복 지원 불가" */
    private static final Pattern NAMES_ONE = Pattern.compile("[가-힣)](?:과|와|의) ?(?:중복|이중|동시|병행)");
    /** 넓게 가리키는 말. 이 말이 없으면 문장에 이름을 적은 지원만 제한한다. */
    private static final Pattern WIDE = Pattern.compile("(?<![가-힣])타 ?[가-힣]|다른|유사|기타|동일한? ?(?:목적|성격|내용|사유)|외부|교외"
            + "|정부|지자체|자치단체|(?:국가|공공|민간|학교|기관|단체)[^\\n]{0,20}로부터|(?<![가-힣])등[과은의을 ]|금 등|(?:등록금|수업료)[을를의]? ?전액|등록금 ?성");
    private static final Pattern OTHERS = Pattern.compile("(?<!(?:재단|장학회|진흥원|기관|기금)의 ?)(?:(?<![가-힣])타 ?[가-힣]|다른)|유사|기타|정부|지자체");
    /** 한 기관이 주는 지원끼리의 이야기. "본 장학재단 내 중복 신청 불가", "진흥원의 타 장학금과 중복 불가" */
    private static final Pattern WITHIN = Pattern.compile("(?:재단|장학회|진흥원|기관|기금)(?: ?내|의 ?(?:타 ?[가-힣]|다른))|(?<!기)간 ?중복|(?:분야|유형|항목)별|(?:분야|유형|항목) ?간|진흥원 장학금");

    /**
     * 제한 뒤에 적은 예외. 예외로 둔 지원은 제한하는 지원이 아니다. ", 단 청년내일채움공제 사업과는 중복 허용", 목록 안의 "(예외자금) …"
     * "재단 국가장학금과 …"의 '단'이나, 안 된다는 말이 함께 있는 "단, 국가장학금과 중복 불가, 교내장학금은 가능"은 예외로 보지 않는다.
     */
    private static final Pattern EXCEPTION = Pattern.compile("(?<![가-힣])(?:단|다만)[, ](?:(?!불가|금지|제외(?!한|하고)|제한(?! ?없))[^\\n.()]){0,80}?"
            + "(?<!불 ?)(?:가능|허용|무관)|(?m:^)(?:예외(?!적| ?없)|\\([^()\\n]{0,15}예외(?!적| ?없)[^()\\n]{0,15}\\))[^\\n]*");

    /** 정책 이름에서 떼는 말: 괄호 안, 연도, "Ⅰ유형", 끝의 "지원사업" */
    private static final Pattern BRACKETS = Pattern.compile("\\([^()]*\\)|\\[[^\\[\\]]*]|20\\d\\d년?도?");
    private static final Pattern NAME_TAIL = Pattern.compile("[Ii\\d]*유형.*$|(?:지원|사업|운영|지급|신청|접수|발급|안내|제도|확대|추가)+$");
    /** 여러 정책이 함께 쓰는 이름. 문장에 나와도 그 정책을 가리킨다고 볼 수 없다. */
    private static final Pattern COMMON_NAME = Pattern.compile("(?:대학생|청년|청소년|성적|우수|희망|특기|일반|다자녀|저소득|신입생|재학생|복지|장애인|어르신|노인|아동"
            + "|여성|특별|미래|인재|꿈|지역|주민|자녀|농업인|소상공인|교육|문화|주거|생활|안정|정착|주택)*(?:장학금|장학생|장학|학자금|생활비|의료비|교육비|수당|서비스|바우처|이용권|급여)?");
    /**
     * 사람의 처지나 곳, 그런 사람을 돕는 법의 이름. "저소득층", "국가유공자", "한부모가족"은 정책 이름이어도 문장에서는 대상을 설명하는 말이다.
     * 생계급여·의료급여·교육급여는 지원의 이름이기도 해서 이름으로 본다.
     */
    private static final Pattern SITUATION = Pattern.compile("(?!(?:생계|의료|교육)급여$)(?:국민|국가|독립|참전|보훈|저소득|한부모|조손|다문화|다자녀|기초|생활|보장|차상위|의료|생계|교육|맞춤형"
            + "|북한이탈|장애인|노인|가장|학교밖|청소년|출산|전입|유공자|유족|주민|계층|층|가족|가정|가구|세대|대상자|수급자|급여|등|및"
            + "|어린이집|유치원|지역아동센터)+");
    private static final int MIN_NAME_LENGTH = 4;

    private final List<Tracked> tracked;
    private final Set<Long> restricted;
    private final Set<Pair> allowed;

    /**
     * @param tracked    받고 있거나 신청한 정책
     * @param restricted 그 정책들과 중복 수혜 제한 관계로 등록된 정책
     * @param allowed    함께 받을 수 있다고 등록된 두 정책
     */
    DuplicateLimits(List<Notice> tracked, Set<Long> restricted, Set<Pair> allowed) {
        this.tracked = tracked.stream().map(Tracked::of).toList();
        this.restricted = Set.copyOf(restricted);
        this.allowed = Set.copyOf(allowed);
    }

    /** @param names 목록에 없어 이름만 적은 받은 지원 */
    public static DuplicateLimits of(Collection<Policy> tracked, Collection<String> names, Set<Long> restricted, Set<Pair> allowed) {
        return tracked.isEmpty() && names.isEmpty() && restricted.isEmpty() ? NONE
                : new DuplicateLimits(Stream.concat(tracked.stream().map(Notice::of), names.stream().map(Notice::named)).toList(),
                        restricted, allowed);
    }

    /** 이 정책에서 확인할 중복 제한. 없으면 empty */
    public Optional<Found> of(Policy policy) {
        return tracked.isEmpty() && restricted.isEmpty() ? Optional.empty() : of(Notice.of(policy));
    }

    Optional<Found> of(Notice policy) {
        Target target = Target.of(policy);
        List<Tracked> others = tracked.stream()
                .filter(other -> !other.target().isSame(target))
                .filter(other -> !isAllowed(other.target().notice(), policy))
                .toList();
        // 문장을 찾는 일은 느려서, 이어질 수 있는 정책인지 먼저 본다(판정 작업은 정책 수천 건을 한꺼번에 본다)
        List<LimitSentence> sentences = mayConcern(target, others) ? policy.sentences() : List.of();
        return others.stream()
                .map(other -> sentenceAbout(sentences, target, other.target())
                        .map(sentence -> new Found(other.target().notice().name(), false, sentence, policy.sourceUrl())))
                .flatMap(Optional::stream)
                .findFirst()
                .or(() -> others.stream()
                        .map(other -> sentenceAbout(other.sentences(), other.target(), target)
                                .map(sentence -> new Found(other.target().notice().name(), true, sentence, other.target().notice().sourceUrl())))
                        .flatMap(Optional::stream)
                        .findFirst())
                .or(() -> restricted.contains(policy.id()) ? Optional.of(new Found(null, false, null, policy.sourceUrl())) : Optional.empty());
    }

    /** 이 정책의 공고가 others 가운데 하나라도 말할 수 있는지. 받은 지원이 많아도 느려지지 않게 종류는 모아서 한 번씩만 찾는다. */
    private static boolean mayConcern(Target target, List<Tracked> others) {
        Set<AidKind> kinds = EnumSet.noneOf(AidKind.class);
        others.forEach(other -> kinds.addAll(other.target().kinds()));
        List<String> texts = target.notice().texts();
        if (kinds.stream().anyMatch(kind -> target.kinds().contains(kind) || texts.stream().anyMatch(kind::mentionedIn))) {
            return true;
        }
        List<String> titles = others.stream().flatMap(other -> other.target().titles().stream()).toList();
        return !titles.isEmpty() && texts.stream().map(text -> text.replace(" ", "")).anyMatch(text -> titles.stream().anyMatch(text::contains));
    }

    /** 함께 받을 수 있다고 등록된 두 정책인지. 이름만 적은 지원에는 등록된 관계가 없다. */
    private boolean isAllowed(Notice other, Notice policy) {
        return other.id() != null && allowed.contains(new Pair(other.id(), policy.id()));
    }

    /** self의 공고 문장 가운데 other를 가리키는 첫 문장 */
    private static Optional<String> sentenceAbout(List<LimitSentence> sentences, Target self, Target other) {
        if (sentences.isEmpty() || self.allows(other)) {
            return Optional.empty();
        }
        // 자른 글에는 이름이 빠져 있을 수 있어 자르기 전의 글에서 찾고, 보여줄 글에도 이름이 나오는 문장을 먼저 준다
        List<LimitSentence> found = sentences.stream().filter(limit -> concerns(limit, limit.source(), self, other)).toList();
        return found.stream().filter(limit -> concerns(limit, limit.text(), self, other)).findFirst()
                .or(() -> found.stream().findFirst())
                .map(LimitSentence::text);
    }

    private static boolean concerns(LimitSentence limit, String text, Target self, Target other) {
        String sentence = EXCEPTION.matcher(text).replaceAll("");
        // 이름을 바로 적었으면 "국가장학금과 본 장학금 간 중복 불가"처럼 써도 그 지원을 말한다
        if (other.namedIn(sentence) || other.kinds().stream().anyMatch(kind -> kind.isOneProgramme() && kind.limitedBy(sentence))) {
            return true;
        }
        if (WITHIN.matcher(sentence).find() && !OTHERS.matcher(sentence).find()) {
            return self.sameOrganization(other)
                    && (self.sharesKind(other) || other.kinds().stream().anyMatch(kind -> kind.limitedBy(sentence)));
        }
        boolean wide = WIDE.matcher(sentence).find();
        if (other.kinds().stream().anyMatch(kind -> kind.limitedBy(sentence) && (wide || !kind.isForOthers(sentence, other.notice().name())))) {
            return true;
        }
        // 무엇과의 중복인지 적지 않았거나 "유사사업"처럼만 적었으면 같은 종류의 지원을 말한다
        return !limit.named() && self.sharesKind(other)
                && (wide || limit.unclear() && !NAMES_ONE.matcher(sentence).find());
    }

    /** 번호 순서와 관계없이 같은 두 정책 */
    public record Pair(Long smaller, Long larger) {

        public Pair {
            if (smaller > larger) {
                Long swapped = smaller;
                smaller = larger;
                larger = swapped;
            }
        }
    }

    /**
     * 확인할 중복 제한.
     *
     * @param trackedName     받고 있거나 신청한 정책의 이름. 등록된 관계만 있으면 null
     * @param inTrackedNotice 문장이 받고 있거나 신청한 정책의 공고에 있으면 true, 보려는 정책의 공고에 있으면 false
     * @param sentence        공고에 적힌 제한 문장. 등록된 관계만 있으면 null
     * @param sourceUrl       그 문장이 있는 공고
     */
    public record Found(String trackedName, boolean inTrackedNotice, String sentence, String sourceUrl) {
    }

    /**
     * 공고 하나에서 쓰는 값. 이름만 적은 지원({@link #named})은 이름 말고는 비어 있다.
     *
     * @param representative 같은 정책이 여러 번 올라와 묶였을 때(Policy.duplicateOf) 대표의 ID. 묶이지 않았으면 자기 ID.
     *                       이 값이 같으면 같은 정책이라 중복을 따지지 않는다.
     */
    record Notice(Long id, Long representative, String name, String organization, List<String> texts, String sourceUrl) {

        static Notice of(Policy policy) {
            return new Notice(policy.getId(), Objects.requireNonNullElse(policy.getDuplicateOf(), policy.getId()), policy.getName(), policy.getOrganization(),
                    Stream.of(policy.getTargetText(), policy.getSelectionCriteria(), policy.getSupportContent(), policy.getApplyMethodText())
                            .filter(Objects::nonNull).toList(),
                    policy.getSourceUrl());
        }

        /** 회원이 목록에서 찾지 못해 이름만 적은 지원 */
        static Notice named(String name) {
            return new Notice(null, null, name, null, List.of(), null);
        }

        List<LimitSentence> sentences() {
            return DuplicateLimitSentences.all(Stream.of(name, organization).filter(Objects::nonNull).toList(), texts.toArray(String[]::new));
        }
    }

    private record Tracked(Target target, List<LimitSentence> sentences) {

        static Tracked of(Notice notice) {
            return new Tracked(Target.of(notice), notice.sentences());
        }
    }

    /**
     * 문장이 가리키는지 볼 정책.
     *
     * @param titles  문장에서 찾을 만큼 고유한 이름. 없으면 빈 목록
     * @param names   이 정책 하나를 가리키는 말(고유한 이름, 국가장학금). 없으면 빈 목록
     * @param allowed 이 정책과는 함께 받을 수 있다는 말. "국가장학금과 중복수혜 가능", "타 장학금 수혜자 제외(국가장학금 제외)"
     */
    private record Target(Notice notice, Set<AidKind> kinds, List<String> titles, List<Pattern> names, List<Pattern> allowed) {

        private static final String NEAR = "(?!불|않|없|제외|종료|만료|끝| 후)[^\\n.]";
        /** "수혜가 가능한 대학", "등록금이 가능한 자"는 함께 받을 수 있다는 말이 아니다. */
        private static final String POSSIBLE = "(?<!불 ?)가능(?!한 ?(?:대학|학교|기관|지역|곳|자|학생|사람|분|경우))";
        /** "신청 가능"은 자격이나 시기를 말할 때도 쓰여서, 앞에 중복이나 받는 사람 이야기가 있을 때만 함께 받을 수 있다는 말로 본다. */
        private static final String IS_ALLOWED = "(?:(?:" + NEAR + "){0,20}(?:허용|무관|상관 ?없|관계 ?없)"
                + "|(?:(?!신청|접수|지원|이용|참여|가입|발급)" + NEAR + "){0,20}" + POSSIBLE
                + "|(?:" + NEAR + "){0,16}?(?:중복|이중|동시|함께|같이|병행|수[혜헤]|수급|수령|받|대상자)(?:" + NEAR + "){0,14}" + POSSIBLE
                // "교내외 장학금"의 '외'는 뺀다는 말이 아니다
                + "|(?:(?!자|생|수급|수혜|받)[^\\n()]){0,14}(?:제외\\)|제외한|제외하고|(?<![내교해국관])외 |이외))";

        static Target of(Notice notice) {
            Set<AidKind> kinds = AidKind.of(notice.name(), notice.organization());
            List<String> titles = new ArrayList<>(title(notice.name()).stream().toList());
            if (notice.id() == null) {
                // 회원은 "국장"처럼 줄여 적기도 해서 정식 이름으로도 견준다
                String formal = AidNicknames.formal(notice.name());
                kinds.addAll(AidKind.of(formal, null));
                title(formal).filter(title -> !titles.contains(title)).ifPresent(titles::add);
            }
            List<Pattern> names = new ArrayList<>(titles.stream().map(Target::spaced).toList());
            if (kinds.contains(AidKind.NATIONAL_SCHOLARSHIP)) {
                names.add(AidKind.NATIONAL_SCHOLARSHIP.mention());
            }
            return new Target(notice, kinds, titles, names, names.stream().map(name -> Pattern.compile(name.pattern() + IS_ALLOWED)).toList());
        }

        /**
         * 다른 쪽이 이 지원 자신인지. 이름만 적은 지원은 고유한 이름이 같은 정책을 그 지원으로 본다.
         * "성적장학금"처럼 여러 기관이 함께 쓰는 이름은 같은 지원인지 알 수 없어 다른 것으로 본다.
         */
        boolean isSame(Target other) {
            return notice.id() == null ? titles.stream().anyMatch(other.titles::contains)
                    : Objects.equals(notice.representative(), other.notice.representative());
        }

        /** 문장에서 찾을 만큼 고유한 이름 */
        private static Optional<String> title(String name) {
            String title = name == null ? "" : BRACKETS.matcher(name).replaceAll(" ").replaceAll("[^가-힣A-Za-z0-9]", "");
            title = NAME_TAIL.matcher(title).replaceFirst("");
            return title.length() < MIN_NAME_LENGTH || COMMON_NAME.matcher(title).matches() || SITUATION.matcher(title).matches()
                    ? Optional.empty() : Optional.of(title);
        }

        /** 띄어쓰기가 달라도 찾는다. 그 지원을 받는 사람이어야 한다는 조건("기초연금 수급자로서")은 뺀다. */
        private static Pattern spaced(String title) {
            return Pattern.compile(title.chars().mapToObj(Character::toString).collect(Collectors.joining(" ?"))
                    + AidKind.NOT_REQUIRED);
        }

        boolean namedIn(String text) {
            return names.stream().anyMatch(name -> name.matcher(text).find());
        }

        boolean sharesKind(Target other) {
            return kinds.stream().anyMatch(other.kinds::contains);
        }

        boolean sameOrganization(Target other) {
            return notice.organization() != null && notice.organization().equals(other.notice.organization());
        }

        /** 이 공고가 다른 쪽과는 함께 받을 수 있다고 적었는지 */
        boolean allows(Target other) {
            return other.allowed.stream().anyMatch(allowed -> notice.texts().stream().anyMatch(text -> allowed.matcher(text).find()));
        }
    }
}
