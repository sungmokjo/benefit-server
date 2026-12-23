package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.example.benefit.domain.collection.entity.CollectionSource;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RuleDraftTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void 나이와_성별과_소득_코드를_조건으로_바꾼다() {
        assertThat(conditions(Map.of("JA0110", "19", "JA0111", "34", "JA0101", "Y", "JA0201", "Y", "JA0202", "Y", "JA0203", "Y")))
                .containsExactly("age BETWEEN [19, 34]", "gender EQ MALE", "householdMonthlyIncome LTE 100");
        assertThat(conditions(Map.of("JA0110", "0", "JA0111", "120", "JA0101", "Y", "JA0102", "Y"))).isEmpty();
        assertThat(conditions(Map.of("JA0201", "Y", "JA0202", "Y", "JA0203", "Y", "JA0204", "Y", "JA0205", "Y"))).isEmpty();
        assertThat(unstructured(Map.of("JA0204", "Y", "JA0205", "Y"))).containsExactly("소득");
    }

    /** 수집한 정책에서 나이 코드 18~44세 746건 가운데 원문에 44가 있는 것은 1%였다(2026-12-23). */
    @Test
    void 정부24_나이_코드는_원문에_그_나이가_있을_때만_조건으로_바꾼다() {
        Map<String, String> codes = Map.of("JA0110", "18", "JA0111", "44");

        assertThat(lines(draft(codes, "신청일 기준 18세 이상 44세 이하"))).containsExactly("age BETWEEN [18, 44]");
        RuleDraft noText = draft(codes, "도내 거주자. 문의 044-1244-1800");
        assertThat(lines(noText)).isEmpty();
        assertThat(noText.notes()).anyMatch(note -> note.contains("18~44세"));
        assertThat(lines(draft(Map.of("JA0110", "65", "JA0111", "120"), "만 65세 이상 어르신"))).containsExactly("age GTE 65");
        assertThat(lines(draft(Map.of("JA0110", "19", "JA0111", "34"), "19~34세 청년"))).containsExactly("age BETWEEN [19, 34]");
        assertThat(lines(draft(Map.of("JA0110", "19", "JA0111", "39"), "만19-39세"))).containsExactly("age BETWEEN [19, 39]");
    }

    /** 온통청년 화면은 연령제한여부가 Y면 '제한없음', 아니면 최소~최대 나이로 보여준다. */
    @Test
    void 온통청년은_제한_없음_표시가_아닐_때만_원본의_나이를_쓴다() {
        assertThat(lines(youth("N", 19, 39))).containsExactly("age BETWEEN [19, 39]");
        assertThat(lines(youth("N", 0, 0))).isEmpty();
        assertThat(lines(youth("Y", 0, 0))).isEmpty();
        RuleDraft conflicting = youth("Y", 19, 39);
        assertThat(lines(conflicting)).isEmpty();
        assertThat(conflicting.notes()).anyMatch(note -> note.contains("제한 없음") && note.contains("19~39세"));
    }

    @Test
    void 같은_묶음의_코드가_여럿이면_또는으로_묶고_비교할_수_없는_코드가_섞이면_묶음_전체를_비교하지_않는다() {
        assertThat(conditions(Map.of("JA0326", "Y", "JA0327", "Y", "JA0412", "Y")))
                .containsExactly("OR(employmentStatus EQ EMPLOYED, employmentStatus EQ SEEKING)", "homeless EQ true");
        assertThat(conditions(Map.of("JA0327", "Y", "JA0313", "Y"))).isEmpty();
        assertThat(unstructured(Map.of("JA0327", "Y", "JA0313", "Y"))).containsExactly("대상 특성");
        assertThat(conditions(Map.of("JA0322", "Y", "JA0410", "Y"))).isEmpty();
        assertThat(unstructured(Map.of("JA0322", "Y", "JA0410", "Y"))).isEmpty();
    }

    /** 초안을 그대로 규칙 폴더에 넣으면 검사에서 걸려야 한다. 걸리는 곳은 사람이 채울 발췌와 기대 판정표뿐이다. */
    @Test
    void 초안_그대로는_규칙_파일_검사를_통과하지_못한다() {
        RuleDraft draft = draft(Map.of("JA0110", "19", "JA0111", "34", "JA0203", "Y", "JA0326", "Y", "JA0327", "Y"));

        List<String> problems = catchThrowableOfType(RuleFileException.class, () -> new RuleFileReader(JSON)
                .read("GOV24-A100.json", JSON.writeValueAsString(draft.json()))).problems();

        assertThat(problems).hasSize(5).allMatch(problem -> problem.contains("excerpt") || problem.contains("examples"));
    }

    private static RuleDraft draft(Map<String, String> codes) {
        return draft(codes, "19세부터 34세까지");
    }

    private static RuleDraft draft(Map<String, String> codes, String text) {
        return RuleDraft.of(new RuleDraft.Source(CollectionSource.GOV24, "A100", "정책", "https://www.gov.kr/A100", text, codes,
                RuleDraft.YouthAge.NONE));
    }

    private static RuleDraft youth(String limitYn, int min, int max) {
        return RuleDraft.of(new RuleDraft.Source(CollectionSource.YOUTH_CENTER, "P1", "정책", "https://a.kr", "청년", Map.of(),
                new RuleDraft.YouthAge("Y".equals(limitYn), min, max)));
    }

    private static List<String> conditions(Map<String, String> codes) {
        return lines(draft(codes));
    }

    private static List<String> unstructured(Map<String, String> codes) {
        return maps(draft(codes).json().get("unstructured")).stream().map(node -> (String) node.get("name")).toList();
    }

    private static List<String> lines(RuleDraft draft) {
        Function<Map<String, Object>, String> line = node -> node.get("field") + " " + node.get("operator") + " " + node.get("value");
        return maps(maps(List.of(draft.json().get("rules"))).getFirst().get("conditions")).stream()
                .map(node -> node.containsKey("logic")
                        ? node.get("logic") + maps(node.get("conditions")).stream().map(line).collect(Collectors.joining(", ", "(", ")"))
                        : line.apply(node))
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> maps(Object nodes) {
        return Arrays.stream(((List<?>) nodes).toArray()).map(node -> (Map<String, Object>) node).toList();
    }
}
