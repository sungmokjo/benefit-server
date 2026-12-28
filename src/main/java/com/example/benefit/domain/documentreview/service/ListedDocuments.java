package com.example.benefit.domain.documentreview.service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 서류 마스터에 없는 서류를 그 정책의 '그 밖의 서류' 원문에 적힌 이름으로 알아본다. 예: 사업자등록증, 재직증명서, 신청서.
 * 돌려주는 이름은 언제나 공고에 적힌 말이라, 올린 서류에만 있는 글은 결과에 남지 않는다.
 */
final class ListedDocuments {

    /** 이름을 나누는 기호와 말. 괄호 안에 다른 서류를 적기도 해서 괄호에서도 나눈다. */
    private static final Pattern SEPARATOR = Pattern.compile("[,，/:;\\n\\-]|\\s(?:또는|혹은|및)\\s|또는\\s");
    private static final Pattern BRACKETS = Pattern.compile("\\([^()]*\\)|\\[[^\\[\\]]*]");
    private static final Pattern BRACKET = Pattern.compile("[()\\[\\]]");
    private static final Pattern TRAILER = Pattern.compile("\\s*(?:사본|원본|각?\\s*\\d+\\s*[부통]|등)$");
    private static final Pattern NAME = Pattern.compile(".*(?:서|증|장|표|원|증명|수첩)$");
    /** 어느 서류나 이렇게 끝나서 무엇인지 알 수 없는 이름 */
    private static final Set<String> TOO_BROAD = Set.of("증명서", "확인서", "증명원", "확인증", "증빙서");
    private static final Pattern MARKS = Pattern.compile("[\\s·ㆍ․‧∙・･⋅•.｢｣「」]+");
    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 40;
    /** 공고의 이름이 더 길 때('공급업체의 사업자등록증') 서류 제목만으로 알아보려면 제목이 이만큼은 길어야 한다. */
    private static final int MIN_TITLE_LENGTH = 5;

    private static final Pattern HEALTH_INSURANCE = Pattern.compile("건강보험");
    private static final Pattern HEALTH = Pattern.compile(
            "건강|검진|진단|진료|소견|장애|임신|임산|산모|출산|난임|시술|수술|치료|처방|투약|입원|퇴원|병원|의료|요양|질환|질병|정신|상담|중독|재활|간병");

    private ListedDocuments() {
    }

    /**
     * 서류 앞부분의 한 줄이 공고에 적힌 이름과 같거나 그 이름으로 끝나면('청년 월세 지원 신청서'와 '신청서') 그 이름.
     * 글 가운데 나온 이름은 제목이 아니므로 보지 않는다. 여럿이면 가장 긴 이름.
     *
     * @param heads      서류 앞부분 글
     * @param sourceText '그 밖의 서류'의 공고 원문. 없으면 null
     */
    static Optional<String> find(List<String> heads, String sourceText) {
        if (sourceText == null) {
            return Optional.empty();
        }
        List<String> titles = heads.stream().flatMap(String::lines)
                .map(line -> squash(BRACKETS.matcher(line).replaceAll("")))
                .filter(line -> line.length() >= MIN_LENGTH).toList();
        return namesIn(sourceText).stream()
                .flatMap(name -> titles.stream().flatMap(title -> matched(name, title).stream()))
                .max(Comparator.comparingInt(name -> squash(name).length()));
    }

    /** 건강에 관한 서류인지. 민감정보 동의가 없으면 이름도 남기지 않는다. '건강보험' 서류는 건강 상태를 적은 것이 아니다. */
    static boolean aboutHealth(String name) {
        return HEALTH.matcher(HEALTH_INSURANCE.matcher(squash(name)).replaceAll("")).find();
    }

    private static Optional<String> matched(String name, String title) {
        String squashed = squash(name);
        if (title.endsWith(squashed) || DocumentTitles.nearlyEndsWith(title, squashed)) {
            return Optional.of(name);
        }
        return title.length() >= MIN_TITLE_LENGTH && isName(title) && squashed.endsWith(title) ? Optional.of(title) : Optional.empty();
    }

    /** 괄호를 뺀 이름과 괄호 안의 이름. "건강보험증 사본(또는 건강보험자격확인서)" → 건강보험증, 건강보험자격확인서 */
    private static List<String> namesIn(String sourceText) {
        return Arrays.stream(new String[]{BRACKETS.matcher(sourceText).replaceAll(""), BRACKET.matcher(sourceText).replaceAll(",")})
                .flatMap(SEPARATOR::splitAsStream)
                .map(part -> TRAILER.matcher(part.strip()).replaceAll("").strip())
                .filter(part -> part.length() <= MAX_LENGTH && isName(squash(part)))
                .distinct()
                .toList();
    }

    private static boolean isName(String squashed) {
        return squashed.length() >= MIN_LENGTH && NAME.matcher(squashed).matches() && !TOO_BROAD.contains(squashed);
    }

    private static String squash(String text) {
        return MARKS.matcher(text).replaceAll("");
    }
}
