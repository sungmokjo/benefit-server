package com.example.benefit.domain.documentreview.service;

import com.example.benefit.domain.document.parser.DocumentNames;
import com.example.benefit.domain.documentreview.service.DocumentTypeClassifier.Candidate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 서류 제목으로 종류를 찾는다. 사진에서 읽은 제목은 비슷한 글자로 조금씩 바뀌곤 해서("납부확인서" → "남부확인서"),
 * 똑같은 제목이 없으면 거의 같은 제목까지 본다.
 */
final class DocumentTitles {

    /** 거의 같은지는 이보다 긴 제목만 본다. 짧으면 다른 말과 헷갈린다. */
    private static final int MIN_SIMILAR_LENGTH = 5;
    private static final int JAMO_PER_SYLLABLE = 3;
    private static final char FIRST_SYLLABLE = '가';
    private static final char LAST_SYLLABLE = '힣';

    /**
     * 그 서류 자신의 제목일 때만 뜻이 분명한 이름(공백·괄호를 뺀 모양). 공고에 적힌 '이체확인증'은 월세 이체가 아닐 수 있어
     * 공고에서도 찾는 별칭({@link DocumentNames})에는 넣지 않는다.
     */
    private static final Map<String, List<String>> TITLES = Map.of(
            "건강보험 자격득실 확인서", List.of("자격득실확인서"),
            "월세 이체 내역", List.of("이체내역", "이체확인증", "이체확인서", "이체결과확인서", "송금확인증"),
            "통장 사본", List.of("예금통장"),
            "신분증 사본", List.of("운전면허증", "여권PASSPORT", "대한민국여권", "PASSPORT대한민국"),
            "졸업증명서", List.of("졸업증명서", "졸업예정증명서"),
            "장애인증명서", List.of("장애인증명서", "장애인등록증", "장애인복지카드"));

    /** 이름이 달라도 그 서류로 알아보지만, 대신 받아 주는지는 공고마다 다른 서류 */
    private static final Map<String, List<Substitute>> SUBSTITUTES = Map.of(
            "졸업증명서", List.of(new Substitute("졸업예정증명서", List.of("졸업예정"))),
            "장애인증명서", List.of(new Substitute("장애인등록증", List.of("장애인등록증", "복지카드")),
                    new Substitute("장애인복지카드", List.of("장애인등록증", "복지카드"))));

    private DocumentTitles() {
    }

    /** heads(서류 앞부분 글)에 제목이 그대로 있는 후보. 둘 이상이면 알 수 없는 것으로 본다. */
    static Optional<Candidate> exact(List<String> heads, List<Candidate> candidates) {
        List<String> texts = heads.stream().map(DocumentTitles::squash).toList();
        List<Candidate> matched = candidates.stream()
                .filter(candidate -> titlesOf(candidate).stream().anyMatch(title -> texts.stream().anyMatch(text -> text.contains(title))))
                .toList();
        return matched.size() == 1 ? Optional.of(matched.getFirst()) : Optional.empty();
    }

    /** heads에 거의 같은 제목이 있는 후보 중 가장 비슷한 것. 똑같이 비슷한 후보가 둘 이상이면 알 수 없는 것으로 본다. */
    static Optional<Candidate> similar(List<String> heads, List<Candidate> candidates) {
        List<String> texts = heads.stream().map(DocumentTitles::squash).toList();
        Candidate best = null;
        double bestDifference = Double.MAX_VALUE;
        boolean tied = false;
        for (Candidate candidate : candidates) {
            double difference = titlesOf(candidate).stream()
                    .filter(title -> title.length() >= MIN_SIMILAR_LENGTH)
                    .flatMapToDouble(title -> texts.stream().mapToDouble(text -> difference(text, title)))
                    .min().orElse(Double.MAX_VALUE);
            if (difference < bestDifference) {
                best = candidate;
                bestDifference = difference;
                tied = false;
            } else if (difference == bestDifference) {
                tied = true;
            }
        }
        return bestDifference == Double.MAX_VALUE || tied ? Optional.empty() : Optional.of(best);
    }

    private static List<String> titlesOf(Candidate candidate) {
        List<String> titles = Stream.concat(DocumentNames.aliasesOf(candidate.name()).stream(),
                TITLES.getOrDefault(candidate.name(), List.of()).stream()).toList();
        return titles.isEmpty() ? List.of(squash(candidate.name())) : titles;
    }

    /**
     * text에서 title과 가장 비슷한 곳의 차이(글자 하나당 다른 자모 수). 전체 자모의 1/8 넘게 다르면 비슷하지 않은 것으로 본다.
     * 이 기준이면 '남부확인서'는 납부확인서로 보지만 '재직증명서'를 재학증명서로 보지는 않는다.
     */
    private static double difference(String text, String title) {
        int allowed = title.length() * JAMO_PER_SYLLABLE / 8;
        int smallest = Integer.MAX_VALUE;
        for (int start = 0; start + title.length() <= text.length(); start++) {
            int differing = 0;
            for (int i = 0; i < title.length() && differing <= allowed; i++) {
                differing += differingJamo(text.charAt(start + i), title.charAt(i));
            }
            smallest = Math.min(smallest, differing);
        }
        return smallest <= allowed ? smallest / (double) title.length() : Double.MAX_VALUE;
    }

    private static int differingJamo(char a, char b) {
        if (a == b) {
            return 0;
        }
        if (a < FIRST_SYLLABLE || a > LAST_SYLLABLE || b < FIRST_SYLLABLE || b > LAST_SYLLABLE) {
            return JAMO_PER_SYLLABLE;
        }
        int x = a - FIRST_SYLLABLE;
        int y = b - FIRST_SYLLABLE;
        return (x / 588 == y / 588 ? 0 : 1) + (x % 588 / 28 == y % 588 / 28 ? 0 : 1) + (x % 28 == y % 28 ? 0 : 1);
    }

    /**
     * 올린 서류가 name 대신 낸 다른 서류면 그 서류의 이름. 공고가 그 서류도 받는다고 적었으면 빈 값.
     *
     * @param sourceText 공고에 적힌 그 서류의 원문. 없으면 null
     */
    static Optional<String> substituteFor(String name, String head, String sourceText) {
        String text = squash(head);
        String source = squash(sourceText == null ? "" : sourceText);
        return SUBSTITUTES.getOrDefault(name, List.of()).stream()
                .filter(substitute -> text.contains(substitute.title()) && !text.contains(name))
                .filter(substitute -> substitute.acceptedWords().stream().noneMatch(source::contains))
                .map(Substitute::title)
                .findFirst();
    }

    /**
     * 끝이 name과 자모 하나까지만 다른지(사진에서 글자를 비슷하게 잘못 읽은 것). 공고에는 '재산세 납세증명서'와 '지방세 납세증명서'처럼
     * 비슷한 이름이 많아 {@link #similar}보다 좁게 본다. 짧은 이름은 다른 말과 헷갈려 보지 않는다.
     */
    static boolean nearlyEndsWith(String text, String name) {
        int start = text.length() - name.length();
        return name.length() >= MIN_SIMILAR_LENGTH && start >= 0
                && IntStream.range(0, name.length()).map(i -> differingJamo(text.charAt(start + i), name.charAt(i))).sum() <= 1;
    }

    /** 공백·괄호를 뺀다. 예: "주민등록표 (등본)" → "주민등록표등본" */
    static String squash(String text) {
        return text.replaceAll("[\\s()\\[\\]（）]+", "");
    }

    /**
     * @param title         서류에 적힌 제목(공백·괄호를 뺀 모양)
     * @param acceptedWords 공고에 이 말이 있으면 이 서류도 받는 것
     */
    private record Substitute(String title, List<String> acceptedWords) {
    }
}
