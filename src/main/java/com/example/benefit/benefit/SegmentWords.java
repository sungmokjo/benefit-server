package com.example.benefit.benefit;

import com.example.benefit.common.enums.Segment;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 대상별 목록에서 그 대상을 직접 말하는 정책을 앞에 두기 위한 낱말(API-116, API-036 대상 필터).
 * 정책에는 대상 정보가 없어 목록은 대상별 분야(SEG-01)로 고르고, 이 낱말은 순서에만 쓴다. 자격 판정에는 쓰지 않는다.
 */
final class SegmentWords {

    private static final Map<Segment, List<String>> WORDS = Map.of(
            Segment.UNIVERSITY_STUDENT, List.of("대학생", "대학원생", "대학교"),
            Segment.JOB_SEEKER, List.of("구직", "취업준비", "미취업", "실업"),
            Segment.EARLY_CAREER, List.of("사회초년생", "신규취업", "청년근로자", "청년재직자", "재직청년", "취업청년"),
            Segment.WORKER, List.of("근로자", "재직자", "직장인"),
            Segment.NEWLYWED, List.of("신혼", "예비부부"),
            Segment.MIDDLE_AGED, List.of("중장년", "신중년", "중년"),
            Segment.YOUTH, List.of("청년"));

    private SegmentWords() {
    }

    /** 정책의 이름이나 지원 대상에 가리키는 낱말이 있는 대상(띄어쓰기 무시). */
    static Set<Segment> mentionedIn(String name, String targetText) {
        String text = (name + " " + targetText).replaceAll("\\s+", "");
        return WORDS.entrySet().stream()
                .filter(words -> words.getValue().stream().anyMatch(text::contains))
                .map(Map.Entry::getKey)
                .collect(Collectors.toUnmodifiableSet());
    }
}
