package com.example.benefit.domain.document.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.example.benefit.domain.document.entity.DocumentRequirement;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 원문은 정부24·한국장학재단·온통청년에서 실제로 수집한 문구다(긴 것은 필요한 줄만 남겼다). */
class DocumentTextParserTest {

    @Test
    void 마스터에_있는_서류는_따로_나누고_나머지는_그_밖의_서류_하나에_원문대로_모은다() {
        assertThat(parse("""
                ○ 신청서 / 개인정보 활용 동의서 / 서약서 / 행정정보 공동이용 사전동의서○ 통장사본○ 재학증명서○ 주민등록등본○ 가족관계증명서※ 자세한 사항은 첨부파일 또는 홈페이지 참고"""))
                .containsExactly("통장 사본 필수", "재학증명서 필수", "주민등록등본 필수", "가족관계증명서 필수",
                        "그 밖의 서류 조건부 <신청서, 개인정보 활용 동의서, 서약서, 행정정보 공동이용 사전동의서> 기관확인");
        assertThat(parse("""
                 3. 처방전 각 1부(시술받은 병원에서 발급)
                 4. 약명과 결제내역이 나와있는 영수증 또는 약국봉투 각 1부(약국에서 발행)"""))
                .containsExactly("그 밖의 서류 조건부 <처방전(시술받은 병원에서 발급), 약명과 결제내역이 나와있는 영수증 또는 약국봉투(약국에서 발행)> 기관확인");
    }

    @Test
    void 경우나_시가_붙은_서류는_조건부이고_조건은_원문_그대로_둔다() {
        assertThat(parse("""
                ○ 장학생 신청서 1부○ 재학증명서(신입생은 합격증명서) 1부○ 주민등록등본 (10년 이상 주소변동사항 포함) 1부○ 본인과 친권자의 주소가 상이할 경우 가족관계증명서 1부 추가○ 전/월세 계약서(해당자만 제출)1부"""))
                .containsExactly("재학증명서 필수", "주민등록등본 필수", "가족관계증명서 조건부 <본인과 친권자의 주소가 상이할 경우>",
                        "임대차계약서 사본 조건부 <해당자만 제출>", "그 밖의 서류 조건부 <장학생 신청서 / 신입생은: 합격증명서> 기관확인");
        assertThat(parse("""
                 -주민등록표등본 1부
                －혼인관계증명서 1부(신혼부부인 경우)
                 －장애인증명서 1부(장애인 가구로 신청 시)
                 －신청인 신분증"""))
                .containsExactly("주민등록등본 필수", "혼인관계증명서 조건부 <신혼부부인 경우>", "장애인증명서 조건부 <장애인 가구로 신청 시>",
                        "신분증 사본 필수");
    }

    @Test
    void 때나_내는_사람을_적은_서류도_조건부다() {
        assertThat(parse("""
                2. 건강보험 자격득실 확인서: 신청월 발급본, 발급시 조회 조건 전체
                *건강보험 자격득실 확인서 가입자구분이 구분없음일 때 고용보험자격이력내역서로 대체 제출
                5. 통장 사본: 은행명, 성명, 계좌번호 표기"""))
                .containsExactly("건강보험 자격득실 확인서 필수",
                        "고용보험 피보험자격 이력내역서 조건부 <가입자구분이 구분없음일 때> 기관확인", "통장 사본 필수");
        assertThat(parse("○ 대학(원) 재학(휴학)증명서 1부 (재학생)○ 대학(원) 졸업(수료)증명서 1부 (졸업수료생)○ 건강보험자격득실확인서 1부 (졸업수료생)"))
                .containsExactly("재학증명서 조건부 <재학생>", "졸업증명서 조건부 <졸업수료생>", "건강보험 자격득실 확인서 조건부 <졸업수료생>");
    }

    @Test
    void 경우별로_나눠_적은_서류에는_그_경우를_조건으로_붙인다() {
        assertThat(parse("""
                ① 지원신청서 1부
                ③ 지원 자격 증빙자료 1부 ※ 본인의 지원 자격에 맞게 선택하여 1개만 제출(택1)
                   - 화성시에 주민등록을 둔 경우 ☞ 주민등록 초본(생년월일만 표기)
                   - 화성시 소재 학교에 소속된 경우 ☞ 재학·휴학·졸업증명서"""))
                .containsExactly(
                        "주민등록초본 조건부 <화성시에 주민등록을 둔 경우, 본인의 지원 자격에 맞게 선택하여 1개만 제출(택1)> 기관확인",
                        "재학증명서 조건부 <화성시 소재 학교에 소속된 경우, 본인의 지원 자격에 맞게 선택하여 1개만 제출(택1)> 기관확인",
                        "졸업증명서 조건부 <화성시 소재 학교에 소속된 경우, 본인의 지원 자격에 맞게 선택하여 1개만 제출(택1)> 기관확인",
                        "그 밖의 서류 조건부 <지원신청서, 지원 자격 증빙자료> 기관확인");
    }

    @Test
    void 여럿_중_하나만_내는_서류는_모두_조건부이고_기관에_확인하게_한다() {
        assertThat(parse("○ 대학교 재학증명서○ 대학교 성적증명서○ 가족관계증명서 또는 등본 중 택1"))
                .containsExactly("재학증명서 필수", "성적증명서 필수",
                        "가족관계증명서 조건부 <가족관계증명서 또는 등본 중 택1> 기관확인",
                        "주민등록등본 조건부 <가족관계증명서 또는 등본 중 택1> 기관확인");
        assertThat(parse("* 주민 등록 등본, 차상위 경감 대상 확인서, 건강보험 납부 확인서 (해당 하는 사항 중 1개)"))
                .startsWith("주민등록등본 조건부 <주민 등록 등본, 차상위 경감 대상 확인서, 건강보험 납부 확인서 (해당 하는 사항 중 1개)> 기관확인");
    }

    @Test
    void 담당_공무원이_확인하는_서류는_따로_표시한다() {
        assertThat(parse("""
                - 진단서
                - 본인 명의의 통장사본
                - 주민등록 등본(6개월 이상 거주사실 확인 불가 시 주민등록초본 추가 제출)

                [담당 공무원이 확인하는 서류]
                - 주민등록 등본(개인정보 처리 동의서 제출 시)
                - 국가유공자 확인원"""))
                .containsExactly("진단서 필수", "통장 사본 필수", "주민등록등본 필수 공무원확인",
                        "주민등록초본 조건부 <6개월 이상 거주사실 확인 불가 시>", "그 밖의 서류 조건부 <국가유공자 확인원> 공무원확인 기관확인");
        assertThat(parse("신분증, 주민등록등본(행정정보공동이용 동의시 생략가능)"))
                .containsExactly("신분증 사본 필수", "주민등록등본 필수 공무원확인");
    }

    @Test
    void 신청인도_내고_공무원도_확인하는_나머지_서류는_한_줄에_나눠_적는다() {
        List<ParsedDocument> documents = DocumentTextParser.parse("""
                신청서

                [담당 공무원이 확인하는 서류]
                국가유공자 확인원""");

        assertThat(documents).hasSize(1);
        assertThat(documents.getFirst().conditionText()).isEqualTo("신청서 / [담당 공무원이 확인하는 서류] 국가유공자 확인원");
        assertThat(documents.getFirst().govCheck()).as("신청인이 내는 서류도 있다").isFalse();
    }

    @Test
    void 유효기간은_원문에_적힌_것만_원문_그대로_둔다() {
        assertThat(parse("주민등록초본(과거 주소 이력 포함) 1부(공고일 이후 발급분)"))
                .containsExactly("주민등록초본 필수 {공고일 이후 발급분}");
        assertThat(parse("월세지원 신청서, 임대차계약서 및 최근 3개월간 월세이체 증빙서류, 통장사본"))
                .containsExactly("임대차계약서 사본 필수", "월세 이체 내역 필수 {최근 3개월간}", "통장 사본 필수",
                        "그 밖의 서류 조건부 <월세지원 신청서> 기관확인");
        assertThat(parse("""
                □ 필수 : 주민등록초본(주소변동이력 포함 / 마이데이터 제출 시 초본 제출 불필요)
                □ 해당자에 한함 : 재학증명서(특성화고교졸업예정자)
                ※ 모든 증빙 서류 신청일로부터 30일 이내 발급서류에 한함"""))
                .containsExactly("주민등록초본 필수 {신청일로부터 30일 이내 발급서류}",
                        "재학증명서 조건부 <해당자에 한함, 특성화고교졸업예정자> {신청일로부터 30일 이내 발급서류}");
    }

    @Test
    void 필수와_선택이_적혀_있으면_그대로_따른다() {
        assertThat(parse("""
                임대차계약서(확정일자 날인) 사본(필수)
                신분증(방문신청시 필수지참)(선택)
                추가 증빙서류(등기부등본 등)(선택)"""))
                .containsExactly("임대차계약서 사본 필수", "신분증 사본 선택 <방문신청시 필수지참>",
                        "그 밖의 서류 조건부 <추가 증빙서류(등기부등본 등)(선택)> 기관확인");
    }

    @Test
    void 줄여_쓰거나_묶어_쓴_이름도_알아본다() {
        assertThat(names("○ 재학(휴학)증명서")).containsExactly("재학증명서");
        assertThat(names("○ 주민등록 등/초본 각 1통씩")).containsExactly("주민등록등본", "주민등록초본");
        assertThat(names("신청서 1부 / 등본, 초본")).containsExactly("주민등록등본", "주민등록초본", "그 밖의 서류");
        assertThat(names("월세계약서, 계좌개설확인서, 주민등록증")).containsExactly("임대차계약서 사본", "통장 사본", "신분증 사본");
        assertThat(names("월세지원신청서, 소득·재산 신고서, 임대차계약 및 월세이체 증빙서류, 서약서"))
                .containsExactly("임대차계약서 사본", "월세 이체 내역", "그 밖의 서류");
    }

    @Test
    void 비슷하지만_다른_서류는_마스터에_잇지_않는다() {
        assertThat(parse("○ 건강보험료 자격확인서(자격득실확인서X)"))
                .containsExactly("그 밖의 서류 조건부 <건강보험료 자격확인서(자격득실확인서X)> 기관확인");
        assertThat(names("재직증명서, 사업자등록증, 등기부등본, 수급자증명서")).containsExactly("그 밖의 서류");
        assertThat(parse("""
                ○ 근로능력평가용 진단서 발급비용 지원 신청서
                ○ 진단서 발급 영수증
                ○ 통장사본(압류방지 계좌 사용 불가)"""))
                .containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <근로능력평가용 진단서 발급비용 지원 신청서, 진단서 발급 영수증> 기관확인");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " \n ", "해당없음", "해당없음\n\n[담당 공무원이 확인하는 서류]\n해당없음", "별도 문의",
            "☞ 자세한 내용은 붙임파일을 확인해주시기 바랍니다"})
    void 서류가_적혀_있지_않으면_빈_목록이다(String text) {
        assertThat(DocumentTextParser.parse(text)).isEmpty();
    }

    @Test
    void 저장할_열보다_긴_원문은_잘라_담는다() {
        List<ParsedDocument> documents = DocumentTextParser.parse(
                "주민등록등본(" + "세대주와의 관계가 모두 나오는 ".repeat(100) + "경우)\n" + "기관이 정한 신청서\n".repeat(200) + "위임장\n".repeat(3));

        assertThat(documents).isNotEmpty().allSatisfy(document -> {
            assertThat(document.conditionText() == null ? 0 : document.conditionText().length()).isLessThanOrEqualTo(500);
            assertThat(document.validityText() == null ? 0 : document.validityText().length()).isLessThanOrEqualTo(200);
            assertThat(document.sourceText()).isNotBlank().hasSizeLessThanOrEqualTo(1000);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {".", ",", "1", "/", "및", "(", "각 1부 ", "1부, ", "주민등록등본 또는 "})
    void 이상하게_긴_원문도_금방_끝난다(String repeated) {
        String text = repeated.repeat(16_000);

        assertThatCode(() -> CompletableFuture.supplyAsync(() -> DocumentTextParser.parse(text)).get(10, TimeUnit.SECONDS))
                .as("수집이 원문 하나 때문에 멈추면 안 된다").doesNotThrowAnyException();
    }

    private static List<String> names(String text) {
        return DocumentTextParser.parse(text).stream().map(ParsedDocument::name).toList();
    }

    /** "이름 필수·선택·조건부 <조건> {유효기간} 공무원확인 기관확인" */
    private static List<String> parse(String text) {
        return DocumentTextParser.parse(text).stream().map(DocumentTextParserTest::summary).toList();
    }

    private static String summary(ParsedDocument document) {
        return document.name() + " " + label(document.requirement())
                + (document.conditionText() == null ? "" : " <" + document.conditionText() + ">")
                + (document.validityText() == null ? "" : " {" + document.validityText() + "}")
                + (document.govCheck() ? " 공무원확인" : "")
                + (document.needsAgencyCheck() ? " 기관확인" : "");
    }

    private static String label(DocumentRequirement requirement) {
        return switch (requirement) {
            case REQUIRED -> "필수";
            case OPTIONAL -> "선택";
            case CONDITIONAL -> "조건부";
        };
    }
}
