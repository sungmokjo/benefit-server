package com.example.benefit.domain.comparison.service;

import com.example.benefit.domain.comparison.service.DuplicateLimitSentences.LimitSentence;
import com.example.benefit.domain.policy.entity.Policy;
import java.util.ArrayList;
import java.util.Collection;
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
            + "|정부|지자체|자치단체|(?:국가|공공|민간|학교|기관|단체)[^\\n]{0,20}로부터|(?<![가-힣])등[과은의을 ]|금 등|등록금 ?(?:전액|성)");
    private static final Pattern OTHERS = Pattern.compile("(?<![가-힣])타 ?[가-힣]|다른|유사|기타|정부|지자체");
    /** 한 기관이 주는 지원끼리의 이야기. "본 장학재단 내 중복 신청 불가" */
    private static final Pattern WITHIN = Pattern.compile("(?:재단|장학회|진흥원|기관|기금) ?내|간 ?중복|(?:분야|유형|항목)별|(?:분야|유형|항목) ?간|진흥원 장학금");

    /** 제한 뒤에 적은 예외. 예외로 둔 지원은 제한하는 지원이 아니다. ", 단 청년내일채움공제 사업과는 중복 허용" */
    private static final Pattern EXCEPTION = Pattern.compile("(?:단|다만)[, ][^\\n.()]{0,80}?(?<!불 ?)(?:가능|허용|무관)");

    /** 정책 이름에서 떼는 말: 괄호 안, 연도, "Ⅰ유형", 끝의 "지원사업" */
    private static final Pattern BRACKETS = Pattern.compile("\\([^()]*\\)|\\[[^\\[\\]]*]|20\\d\\d년?도?");
    private static final Pattern NAME_TAIL = Pattern.compile("[Ii\\d]*유형.*$|(?:지원|사업|운영|지급|신청|접수|발급|안내|제도|확대|추가)+$");
    /** 여러 정책이 함께 쓰는 이름. 문장에 나와도 그 정책을 가리킨다고 볼 수 없다. */
    private static final Pattern COMMON_NAME = Pattern.compile("(?:대학생|청년|청소년|성적|우수|희망|특기|일반|다자녀|저소득|신입생|재학생|복지|장애인|어르신|노인|아동"
            + "|여성|특별|미래|인재|꿈|지역|주민|자녀|농업인|소상공인|교육|문화|주거|생활|안정|정착|주택)*(?:장학금|장학생|장학|학자금|생활비|의료비|교육비|수당|서비스|바우처|이용권|급여)?");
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

    public static DuplicateLimits of(Collection<Policy> tracked, Set<Long> restricted, Set<Pair> allowed) {
        return tracked.isEmpty() && restricted.isEmpty() ? NONE
                : new DuplicateLimits(tracked.stream().map(Notice::of).toList(), restricted, allowed);
    }

    /** 이 정책에서 확인할 중복 제한. 없으면 empty */
    public Optional<Found> of(Policy policy) {
        return tracked.isEmpty() && restricted.isEmpty() ? Optional.empty() : of(Notice.of(policy));
    }

    Optional<Found> of(Notice policy) {
        Target target = Target.of(policy);
        List<String> texts = policy.texts();
        List<Tracked> others = tracked.stream()
                .filter(other -> !Objects.equals(other.target().notice().id(), policy.id()))
                .filter(other -> !allowed.contains(new Pair(other.target().notice().id(), policy.id())))
                .toList();
        // 문장을 찾는 일은 느려서, 이어질 수 있는 정책인지 먼저 본다(판정 작업은 정책 수천 건을 한꺼번에 본다)
        List<LimitSentence> sentences = others.stream()
                .anyMatch(other -> target.sharesKind(other.target()) || texts.stream().anyMatch(other.target()::namedOrMentionedIn))
                ? policy.sentences() : List.of();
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

    /** self의 공고 문장 가운데 other를 가리키는 첫 문장 */
    private static Optional<String> sentenceAbout(List<LimitSentence> sentences, Target self, Target other) {
        if (sentences.isEmpty() || self.allows(other)) {
            return Optional.empty();
        }
        return sentences.stream()
                .filter(sentence -> concerns(sentence, self, other))
                .map(LimitSentence::text)
                .findFirst();
    }

    private static boolean concerns(LimitSentence limit, Target self, Target other) {
        String sentence = EXCEPTION.matcher(limit.text()).replaceAll("");
        if (WITHIN.matcher(sentence).find() && !OTHERS.matcher(sentence).find()) {
            return self.sharesKind(other) && self.sameOrganization(other);
        }
        if (other.namedIn(sentence)) {
            return true;
        }
        if (other.kinds().stream().anyMatch(kind -> kind.limitedBy(sentence))) {
            return true;
        }
        // 무엇과의 중복인지 적지 않았거나 "유사사업"처럼만 적었으면 같은 종류의 지원을 말한다
        return !limit.named() && self.sharesKind(other)
                && (WIDE.matcher(sentence).find() || limit.unclear() && !NAMES_ONE.matcher(sentence).find());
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

    /** 공고 하나에서 쓰는 값 */
    record Notice(Long id, String name, String organization, List<String> texts, String sourceUrl) {

        static Notice of(Policy policy) {
            return new Notice(policy.getId(), policy.getName(), policy.getOrganization(),
                    Stream.of(policy.getTargetText(), policy.getSelectionCriteria(), policy.getSupportContent(), policy.getApplyMethodText())
                            .filter(Objects::nonNull).toList(),
                    policy.getSourceUrl());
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
     * @param names   이 정책 하나를 가리키는 말(정책 이름, 국가장학금). 없으면 빈 목록
     * @param allowed 이 정책과는 함께 받을 수 있다는 말. "국가장학금과 중복수혜 가능", "타 장학금 수혜자 제외(국가장학금 제외)"
     */
    private record Target(Notice notice, Set<AidKind> kinds, List<Pattern> names, List<Pattern> allowed) {

        private static final String IS_ALLOWED = "(?:(?:(?!불|않|없|제외)[^\\n.]){0,20}(?<!불 ?)(?:가능|허용|무관|상관 ?없)"
                + "|(?:(?!자|생|수급|수혜|받)[^\\n()]){0,14}(?:제외\\)|제외한|제외하고|외 |이외))";

        static Target of(Notice notice) {
            Set<AidKind> kinds = AidKind.of(notice.name(), notice.organization());
            List<Pattern> names = new ArrayList<>();
            title(notice.name()).map(Target::spaced).ifPresent(names::add);
            if (kinds.contains(AidKind.NATIONAL_SCHOLARSHIP)) {
                names.add(AidKind.NATIONAL_SCHOLARSHIP.mention());
            }
            return new Target(notice, kinds, names, names.stream().map(name -> Pattern.compile(name.pattern() + IS_ALLOWED)).toList());
        }

        /** 문장에서 찾을 만큼 고유한 이름 */
        private static Optional<String> title(String name) {
            String title = name == null ? "" : BRACKETS.matcher(name).replaceAll(" ").replaceAll("[^가-힣A-Za-z0-9]", "");
            title = NAME_TAIL.matcher(title).replaceFirst("");
            return title.length() < MIN_NAME_LENGTH || COMMON_NAME.matcher(title).matches() ? Optional.empty() : Optional.of(title);
        }

        /** 띄어쓰기가 달라도 찾는다. 그 지원을 받는 사람이어야 한다는 조건("기초연금 수급자로서")은 뺀다. */
        private static Pattern spaced(String title) {
            return Pattern.compile(title.chars().mapToObj(Character::toString).collect(Collectors.joining(" ?"))
                    + AidKind.NOT_REQUIRED);
        }

        boolean namedIn(String text) {
            return names.stream().anyMatch(name -> name.matcher(text).find());
        }

        boolean namedOrMentionedIn(String text) {
            return kinds.stream().anyMatch(kind -> kind.mentionedIn(text)) || namedIn(text);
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
