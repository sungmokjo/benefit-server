package com.example.benefit.domain.document.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.tuple;

import com.example.benefit.domain.document.entity.DocumentRequirement;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 구비서류 자리에 서류가 없을 때 신청 방법 글에서 서류를 찾는지 본다. 글은 복지로·정부24·온통청년에서 실제로 수집한 문구다. */
class ApplyTextDocumentsTest {

    @Test
    void 구비서류라고_제목을_단_부분의_서류를_찾는다() {
        assertThat(parse("ㅇ 신청방법 : 군청 주민복지과 또는 읍·면사무소로 신청\nㅇ 제출서류 : 신청서, 유공자증 사본, 통장 사본\nㅇ 지급시기 및 방법 : 매월 25일 신청인 명의 예금계좌에 입금"))
                .containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <신청서, 유공자증 사본>");
        assertThat(parse("""
                국가보훈대상자 사망 후 1년 이내에 유가족이 부평구 복지정책과 또는 거주 동 주민센터에 사망위로금 신청
                <구비서류>
                 1. 사망을 증명할 수 있는 서류 1부
                 2. 신청인의 계좌번호가 기재된 통장 사본 1부
                 3. 가족관계등록부 1부"""))
                .containsExactly("통장 사본 필수", "가족관계증명서 필수", "그 밖의 서류 조건부 <사망을 증명할 수 있는 서류>");
        assertThat(parse("준비물 :신분증, 산모수첩검진일시 : 매주 화목, 오전9시30분 ~11시00분 / 13시00분~17시00분장소 :연수구보건소 2층 모자건강실"))
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <산모수첩>");
    }

    @Test
    void 줄바꿈이_사라져_다음_제목과_붙은_글도_서류까지만_읽는다() {
        assertThat(parse("1) 신청 방법 : 거주지 동 주민센터   - 구비서류 : 신청서, 출생증명서(출생신고가 되어 있는 경우 생략), 장애인 통장사본 2) 지급시기 및 지급방법  - 지급시기 : 신청 후 30일 이내  - 지급방법 : 신청자 계좌에 시 직접 입금"))
                .containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <신청서, 출생증명서(출생신고가 되어 있는 경우 생략)>");
        assertThat(parse("신청기간 : 출생신고일로부터 90일 이내구비서류 : 출산 서비스 통합처리 신청서(읍면동 비치), 신청인통장 사본 1부.신청장소 : 해당 읍면동 주민센터"))
                .containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <출산 서비스 통합처리 신청서(읍면동 비치)>");
        assertThat(parse("ㅇ신청방법 : 방문신청(남구청 6층 복지정책과)ㅇ신청기한 : 참전유공자 사망일로부터 1년이내ㅇ필요서류   - 가족관계증명서  - 참전유공자증  - 사망진단서(원본)  - 선순위유족 통장 및 신분증ㅇ지원금액 : 20만원(1회에 한함)"))
                .containsExactly("가족관계증명서 필수", "통장 사본 필수", "신분증 사본 필수", "그 밖의 서류 조건부 <참전유공자증, 사망진단서(원본)>");
        assertThat(parse("1. 신청방법 : 읍/면/동 행정복지센터 방문 신청2. 구비서류 : 신청서, 국가보훈대상자 확인증(원), 신분증"))
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <신청서, 국가보훈대상자 확인증(원)>");
    }

    @Test
    void 제목_아래_여러_줄로_적은_서류와_조건을_함께_읽는다() {
        assertThat(parse("""
                - 접수장소 : 주민등록지 동 행정복지센터

                - 신청방법(절차)
                   - 효도수당을 지급 받고자 하는 자는 별지 제1호 서식에 따른「효도수당 지급신청서」를 주소지 동 주민센터에 제출

                - 신청 구비 서류
                    - 효도수당 지급신청서 1부
                    - 효도수당을 지급받을 본인계좌 통장 사본 1부
                    - 신청인 신분증서
                    - 위임장(대리 신청의 경우에 한함)

                - 문의처 : 주민센터 (주민등록등본 발급 문의)"""))
                .containsExactly("통장 사본 필수", "신분증 사본 필수", "그 밖의 서류 조건부 <효도수당 지급신청서, 위임장(대리 신청의 경우에 한함)>");
    }

    @Test
    void 문장_속에_지참하라고_적은_서류를_찾는다() {
        assertThat(parse("신분증 지참하여 보건소 문의")).containsExactly("신분증 사본 필수");
        assertThat(parse("거주지 동 행정복지센터(동사무소)에 신분증 지참하여 방문")).containsExactly("신분증 사본 필수");
        assertThat(parse("신분증, 임신확인서, 통장사본 구비하여 산본보건지소 모자건강팀 임산부 본인방문 하여 신청"))
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "그 밖의 서류 조건부 <임신확인서>");
        assertThat(parse("수학여행 후 보호자(시설장) 또는 대상자가 수학여행경비 납입 영수증 및 통장(사본) 지참하여 읍면 행정복지센터에 신청서 작성 제출"))
                .containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <수학여행경비 납입 영수증>");
        assertThat(parse("읍면행정복지센터에 신청(화장장려금 지원신청서, 사망진단서, 화장증명서, 가족관계증명서, 통장사본, 신분증 지참)"))
                .containsExactly("가족관계증명서 필수", "통장 사본 필수", "신분증 사본 필수", "그 밖의 서류 조건부 <화장장려금 지원신청서, 사망진단서, 화장증명서>");
        assertThat(parse("신분증, 주민등록등본, 수급자 증명서(해당자에 한함) 지참하여 보건소 방문 접종"))
                .containsExactly("신분증 사본 필수", "주민등록등본 필수", "그 밖의 서류 조건부 <수급자 증명서(해당자에 한함)>");
    }

    @Test
    void 쌍점_없이_번호나_괄호로_이어_적은_서류도_찾는다() {
        assertThat(parse("신청자 사전 구비서류1. 화장증명서 2. 화장장사용영수증 3. 지급받을 통장사본"))
                .containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <화장증명서, 화장장사용영수증>");
        assertThat(parse("○ 참전명예수당 신청구비 서류 ① 신청서(별지1) ② 유공자증 사본 ③ 통장사본"))
                .containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <신청서(별지1), 유공자증 사본>");
        assertThat(parse("입학일 이후 1개월 이내 필요서류(6종) 구비 후 아동가족과 방문1. 신청서2. 신청인 신분증3. 가족관계증명서(신청일 기준)4. 통장사본"))
                .containsExactly("신분증 사본 필수", "가족관계증명서 필수", "통장 사본 필수", "그 밖의 서류 조건부 <신청서>");
        assertThat(parse("-무추추모의집 관리사무소 및 무주군청 사회복지과-필수서류 : 화장증명서, 가족관계증명서, 사망자 말소자초본 등"))
                .contains("가족관계증명서 필수");
        assertThat(parse("보건소에 의료비 청구의료비 청구시 구비서류 지참(진료확인서, 진료비영수증, 통장사본, 가족관계증명서, 보호자신분증)연간 1인 최대 5만원 지원"))
                .containsExactly("통장 사본 필수", "가족관계증명서 필수", "신분증 사본 필수", "그 밖의 서류 조건부 <진료확인서, 진료비영수증>");
        assertThat(parse("임신부 : 주민등록지 관할 보건소 방문, 신청서 및 구비서류(임신확인서 등) 제출")).containsExactly("그 밖의 서류 조건부 <임신확인서>");
        assertThat(parse("○ 방문 신청\n - 주민센터 : 해당 읍면사무소 방문신청(구비서류: 신분증, 견적서, 어린이집사업자등록증 등)"))
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <견적서, 어린이집사업자등록증>");
    }

    @Test
    void 한_줄에_이어_적은_목록도_항목마다_나눈다() {
        assertThat(parse("신청방법 : 임실군치매안심센터 방문신청제출서류 - 당해연도 처방전 - 신분증, 통장사본 - 보호자 대리 신청시: 보호자 신분증, 가족관계증명서, 위임장(또는 도장)"))
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "가족관계증명서 조건부 <보호자 대리 신청시>",
                        "그 밖의 서류 조건부 <당해연도 처방전 / 보호자 대리 신청시: 위임장(또는 도장)>");
        assertThat(parse("- 구비서류  가. 육아용품비 신청서(주민센터 비치)  나. 통장사본 및 신분증  다. 영유아 육아용품 구입 영수증  라. 셋째아 이상 증빙서류(가족관계등록부 등)"))
                .containsExactly("통장 사본 필수", "신분증 사본 필수", "가족관계증명서 조건부 <셋째아 이상 증빙서류(가족관계등록부 등)>",
                        "그 밖의 서류 조건부 <육아용품비 신청서(주민센터 비치), 영유아 육아용품 구입 영수증>");
        assertThat(parse("1) 신 청 방 법 : 읍면동장의 추천을 받아 신청\n2)) 구 비 서 류\n  -  융자금신청서\n  -  재정보증서\n     ※ 보증인 인감증명서 첨부"))
                .as("한 글자씩 띄어 쓴 제목").singleElement().asString().contains("융자금신청서", "재정보증서", "인감증명서");
        assertThat(parse("구비서류 : 부부 신분증※ 추가 필요서류(※ 신청 시에도 전화 문의 요망) - 다문화가정 : 외국인 등록증 - 등본 상 부부 분리 시 : 가족관계증명서"))
                .as("안내만 든 괄호는 서류 제목이 아니다").contains("신분증 사본 필수").anyMatch(document -> document.startsWith("가족관계증명서 조건부"));
    }

    @Test
    void 목록_안의_묶음_이름에서_끊지_않는다() {
        assertThat(parse("""
                3. 신청권자: 이용자, 친족
                4. 구비서류
                  - 신청서류(읍면동 주민센터 비치)
                  - 신분증
                  - 건강보험증 또는 건강보험료 납부확인서(필요시)"""))
                .as("'신청서류'는 무엇인지 알 수 없는 묶음 이름이라 보여주지 않고, 그 아래 서류는 모두 읽는다")
                .containsExactly("신분증 사본 필수", "건강보험료 납부확인서 조건부 <건강보험증 또는 건강보험료 납부확인서(필요시)>");
        assertThat(parse("- 구비서류 : · 자립정착금: 사용계획서, 지원신청서 등 구비하여 구·군 신청\n · 대학등록금: 지원신청서, 학자금 중복지원방지 동의서 등 구비하여 구·군 신청"))
                .containsExactly("그 밖의 서류 조건부 <자립정착금: 사용계획서, 지원신청서 / 대학등록금: 지원신청서, 학자금 중복지원방지 동의서>");
    }

    @Test
    void 대리로_신청할_때나_신청마다_다른_서류는_그때만_내는_서류다() {
        assertThat(parse("""
                ㅇ 가입방법
                 ① 비대면 가입 : 금융기관 앱 접속 후 적금 가입
                ㅇ 대리가입
                  - 대리자 : 가족 중 1명
                  - 지참서류 : 가족관계증명서, 방문자 신분증"""))
                .containsExactly("가족관계증명서 조건부 <대리가입>", "신분증 사본 조건부 <대리가입>");
        assertThat(parse("○ 신청자 본인 방문시\n신분증을 지참하여 방문\n\n○ 대리자 신청일시\n필요서류 + 가족관계증명서를 지참하여 방문"))
                .containsExactly("신분증 사본 필수", "가족관계증명서 조건부 <대리자 신청일시>");
        assertThat(parse("동 행정복지센터 방문 신청- 참전명예수당 신청 시 제출서류 : 참전유공자증, 통장사본- 사망위로금 신청 시 제출서류 : 가족관계증명서, 통장사본"))
                .containsExactly("통장 사본 조건부 <참전명예수당 신청 시 / 사망위로금 신청 시>", "가족관계증명서 조건부 <사망위로금 신청 시>",
                        "그 밖의 서류 조건부 <참전명예수당 신청 시: 참전유공자증>");
        assertThat(parse("3) 신청시 구비서류 : 화장증명서, 통장 사본 등")).contains("통장 사본 필수");
    }

    @Test
    void 가져오라는_말_앞에_적은_조건은_서류에_붙인다() {
        assertThat(parse("- 등록장애인 및 국가유공자는 복지카드(장애인등록카드), 국가유공자 카드 지참 후 보건소 방문"))
                .containsExactly("그 밖의 서류 조건부 <등록장애인 및 국가유공자는: 복지카드(장애인등록카드), 국가유공자 카드>");
        assertThat(parse("3. 신청권자: 이용자, 친족 또는 법정대리인(위임장, 신분증 지참 필요)"))
                .containsExactly("신분증 사본 조건부 <친족 또는 법정대리인>", "그 밖의 서류 조건부 <친족 또는 법정대리인: 위임장>");
        assertThat(parse("신청인 신분증 지참, 대리인이 신청할 경우 위임장 지참"))
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <대리인이 신청할 경우: 위임장>");
        assertThat(parse(" 4. 대리자(부모님) 가입 - 가족관계증명서(주민번호 13자리 반드시 포함), 부모님 신분증 지참 후 은행 방문 가입"))
                .containsExactly("가족관계증명서 조건부 <대리자(부모님) 가입>", "신분증 사본 조건부 <대리자(부모님) 가입>");
        assertThat(parse("- 신청방법 : 방문(대리 신청 가능)\n- 구비서류 : 신분증")).containsExactly("신분증 사본 필수");
        assertThat(parse("노숙인 발생시 유성구청 사회복지과 방문하여 승차권 신청(신분증 지참)")).as("신청 방법 전체는 조건이 아니다")
                .containsExactly("신분증 사본 필수");
    }

    @Test
    void 공무원이_확인하는_서류는_신청인이_낼_서류와_나눈다() {
        List<ParsedDocument> documents = DocumentTextParser.parse(null, """
                ○ 신청인 제출서류
                 - 신청서, 가족관계증명서 등
                * 자세한 사항은 해당 공고문 반드시 참고

                ○ 공무원 확인가능 서류(신청인 미제출 서류)
                 - 주민등록표 등본""");

        assertThat(documents).extracting(ParsedDocument::name, ParsedDocument::govCheck)
                .containsExactly(tuple("가족관계증명서", false), tuple("주민등록등본", true), tuple("그 밖의 서류", false));
    }

    @Test
    void 지참하라는_말_앞의_장소와_방법은_서류_이름에_넣지_않는다() {
        assertThat(parse("ㅇ난청 소견서 혹은 진단서 구비 필수")).as("'혹은'의 앞 서류를 버리지 않는다")
                .containsExactly("진단서 조건부 <난청 소견서 혹은 진단서>");
        assertThat(parse("임신확인서 또는 산모수첩 지참하여 보건소 방문")).containsExactly("그 밖의 서류 조건부 <임신확인서 또는 산모수첩>");
        assertThat(parse("- 주민센터 : 거주지 읍ㆍ면사무소 주민생활지원팀 및 맞춤형복지팀 방문 사망위로금 신청서 작성 및 가족관계등록부, 유공자증, 통장사본 지참"))
                .containsExactly("가족관계증명서 필수", "통장 사본 필수", "그 밖의 서류 조건부 <사망위로금 신청서, 유공자증>");
        assertThat(parse("- 국립중앙의료원 원무팀(접수, 수납)에 유공자증 지참 후 직접방문")).containsExactly("그 밖의 서류 조건부 <유공자증>");
        assertThat(parse("공고된 양식(신청서, 전시계획서 등)과 개인 포트폴리오 등을 지참하여 방문접수"))
                .containsExactly("그 밖의 서류 조건부 <공고된 양식(신청서, 전시계획서 등), 개인 포트폴리오>");
        assertThat(parse("신장장애인은 의료비지원 신청 → 의료기관은 청구서와 진료내역서를 첨부하여 행정시장에게 청구\nㅇ 복지카드 및 신분증을 지참하여 신청"))
                .as("기관이 내는 서류는 넣지 않는다").containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <복지카드>");
    }

    @Test
    void 서류_뒤의_누리집_주소는_읽지_않는다() {
        assertThat(parse("○ 제출서류\n1. 구직활동계획서 https://www.gov.kr/portal/main\n2. 건강보험 자격득실 확인서 (전체 가입이력) https://www.gov.kr/portal/main?a=1"))
                .containsExactly("건강보험 자격득실 확인서 조건부 <건강보험 자격득실 확인서 (전체 가입이력)>", "그 밖의 서류 조건부 <구직활동계획서>");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "* 신청방법 : 구비서류를 갖춘 후 주소지 읍면동주민센터 방문하여 교통비 신청",
            "① 신청서류 접수(읍․면․동)\n② 자격요건 및 대상자 확정(시군)",
            "신청서를 주소지 읍면동사무소에 제출",
            "제출서류를 지참하여 무주군청 인구활력과 방문 신청",
            "서류 지참하여 관할 읍면동 행정복지센터 방문신청 또는 정부24 온라인 신청",
            "친환경 이용 고객은 친환경 인증 카페 텀블러 지참 방문",
            "위 내용은 사업 안내를 위함으로, 사업 기간 및 제출 서류 등은 반드시 사업 추진 기관의 상세 공고를 확인하시길 바랍니다.",
            "○ 방문 신청 : 주민센터\n○ 구비서류 : 없음",
            "출생신고 시 행정복지센터(신분증 발급 창구)에서 신청",
            "신청방법 : 붙임 장려금 지원신청서 첨부 사망신고일(화장일)로부터 3개월 이내 신청",
            "- 관련 증명서 지참하여 기장종합사회복지관 방문 신청",
            "청구방법 : 청구서 및 구비서류를 첨부하여 보험사에 직접 청구(구비서류 문의 : 보험사 고객센터)",
            "○ 구비 서류 양식 작성 및 증빙서류 구비\n○ 일자리창출과 방문 또는 이메일 신청",
            "* 주민등록상 세대를 같이 하는 가족, 가족관계증명서를 지참한 친족(8촌 이내의 혈족)",
            "1. 읍면 신청접수 - 구비서류 제출2. 군청 서류검토 및 대상자 선정3. 군청 대상자결정 및 지급",
            "- 지급방법 : 수급자 계좌에 시/군/구청장이 직접 입금(압류방지통장 지원불가)"})
    void 서류_이름을_적지_않은_글에서는_찾지_않는다(String applyText) {
        assertThat(parse(applyText)).isEmpty();
    }

    @Test
    void 구비서류_자리에_서류가_적혀_있으면_그것만_쓴다() {
        assertThat(parse("통장사본", "구비서류 : 신분증, 주민등록등본")).containsExactly("통장 사본 필수");
        assertThat(parse("해당없음\n\n[담당 공무원이 확인하는 서류]\n주민등록등본", "구비서류 : 신분증")).containsExactly("주민등록등본 필수");
    }

    @Test
    void 구비서류_자리가_비었거나_해당없음이면_신청_방법_글을_읽는다() {
        for (String documentsText : new String[]{null, "", "해당없음\n\n[담당 공무원이 확인하는 서류]\n해당없음\n\n[본인 확인이 필요한 서류]\n해당없음", "공고문 참조"}) {
            assertThat(parse(documentsText, "○ 방문 신청\n - 주민센터 : 거주지 동 주민센터 방문 신청\n - 신청서류 : 국가유공자증 또는 유족증, 통장사본"))
                    .as(documentsText).containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <국가유공자증 또는 유족증>");
        }
        assertThat(parse("○ 별도 제출서류 없음", "신분증 지참하여 방문")).as("낼 서류가 없다고 적었으면 그대로 둔다").isEmpty();
    }

    @Test
    void 첨부_서식만_있는_정책은_신청_방법_글의_서류와_함께_보여준다() {
        String attached = "보령시 노인 예우 및 복지지원에 관한 조례.hwp\n효도수당 지급 신청서(서식).hwp";
        assertThat(parse(attached, "해당 읍면동 문의\n제출서류 : 신청자의 신분증, 본인계좌 통장사본"))
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "그 밖의 서류 조건부 <효도수당 지급 신청서>");
        assertThat(parse(attached, "제출서류 : 신청서, 신분증")).as("신청서를 두 번 적지 않는다")
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <신청서>");
        assertThat(parse("출산통합처리신청서(어르신여성과).hwp", "ㅇ 신청서류 - 출산통합처리신청서")).containsExactly("그 밖의 서류 조건부 <출산통합처리신청서>");
        assertThat(parse(attached, "제출서류 : 신분증\n대리 신청 시 구비서류 : 위임장")).as("서식은 앞의 조건에 걸리지 않는다")
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <효도수당 지급 신청서 / 대리 신청 시: 위임장>");
        assertThat(parse(attached, "읍면동 방문 신청")).as("신청 방법 글에 서류가 없으면 전처럼 첨부 서식만")
                .containsExactly("그 밖의 서류 조건부 <효도수당 지급 신청서>");
    }

    @Test
    void 지참하라는_말_앞에_나누어_적은_서류를_모두_읽는다() {
        for (String text : List.of("신분증/통장사본 지참하여 방문", "주민센터에 1. 신분증 2. 통장사본 지참", "○ 신분증\n○ 통장사본 지참", "방문 신청 - 신분증 - 통장사본 지참")) {
            assertThat(parse(text)).as(text).containsExactly("신분증 사본 필수", "통장 사본 필수");
        }
        assertThat(parse("내국인:신분증과 주민등록초본 1부외국인:거소신고사실증명 또는 외국인사실증명(발급 1개월 이내), 외국인등록증를 지참하고 위탁의료기관을 방문하여 접종함"))
                .contains("신분증 사본 조건부 <내국인>", "주민등록초본 조건부 <내국인>")
                .anyMatch(document -> document.startsWith("그 밖의 서류 조건부 <외국인: 거소신고사실증명"));
        assertThat(parse("○ 접수처 : 주민센터\n○ 신분증 지참")).as("서류가 아닌 앞말은 넣지 않는다").containsExactly("신분증 사본 필수");
    }

    @Test
    void 첨부_서식은_신청_방법_글에_같은_서류가_있을_때만_뺀다() {
        assertThat(parse("효도수당 지급 신청서.hwp", "구비서류\n - 신청서류(주민센터 비치)\n - 신분증"))
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <효도수당 지급 신청서>");
        assertThat(parse("개인정보 수집이용 동의서.hwp", "제출서류 : 신분증, 부모 동의서"))
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <개인정보 수집이용 동의서, 부모 동의서>");
        assertThat(parse("효도수당 지급 신청서.hwp\n장수축하금 신청서.hwp", "제출서류 : 효도수당 신청서, 신분증")).as("같은 서류만 뺀다")
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <장수축하금 신청서, 효도수당 신청서>");
        assertThat(parse("[별지서식] 국제결혼가정 자녀 입학 지원금 지원 신청서.hwp", "구비서류 : 부여군 국제결혼자녀입학 지원금 지원신청서 1부."))
                .as("한 낱말만 다르게 적은 긴 이름은 같은 서식이다").containsExactly("그 밖의 서류 조건부 <부여군 국제결혼자녀입학 지원금 지원신청서>");
    }

    @Test
    void 첨부_서식이_있어도_신청_방법_글에서_찾은_서류를_잃지_않는다() {
        assertThat(parse("개인정보 수집이용 동의서.hwp", "제출서류 : 사업계획서 작성하여 온라인 제출"))
                .containsExactly("그 밖의 서류 조건부 <개인정보 수집이용 동의서, 사업계획서>");
        assertThat(parse("개인정보 수집이용 동의서.hwp", "구비서류 : 자동차등록증 또는 스티커"))
                .containsExactly("그 밖의 서류 조건부 <개인정보 수집이용 동의서, 자동차등록증 또는 스티커>");
    }

    @Test
    void 제목보다_바깥의_다음_항목은_서류로_읽지_않는다() {
        assertThat(parse("구비서류 : 신분증\n○ 선정 후 재학증명서, 통장사본을 제출하면 지급")).containsExactly("신분증 사본 필수");
        assertThat(parse("구비서류 : 신분증\n○ 사후관리 : 연 1회 재학증명서 제출")).containsExactly("신분증 사본 필수");
        assertThat(parse("- 구비서류\n  · 신분증\n○ 선정 후 재학증명서를 제출하면 지급")).containsExactly("신분증 사본 필수");
        assertThat(parse("  - 구비서류 : 신분증\n선정되면 통장사본을 따로 받습니다")).containsExactly("신분증 사본 필수");
        assertThat(parse("구비서류 : 신분증\n- 통장사본 1부\n- 대리인 : 위임장")).as("이어지는 서류 줄은 읽는다")
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "그 밖의 서류 조건부 <대리인: 위임장>");
    }

    @Test
    void 목록_중간의_서류가_아닌_줄은_건너뛰고_계속_읽는다() {
        assertThat(parse("구비서류\n신청서\n입금 계좌번호\n주민등록등본\n통장사본"))
                .containsExactly("주민등록등본 필수", "통장 사본 필수", "그 밖의 서류 조건부 <신청서>");
        assertThat(parse("- 구비서류\n- 신청서\n- 신청인 계좌번호\n- 신분증")).containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <신청서>");
        assertThat(parse("○ 제출서류\n○ 신청서 1부\n○ 인적사항 및 연락처\n○ 가족관계증명서 1부")).containsExactly("가족관계증명서 필수", "그 밖의 서류 조건부 <신청서>");
        assertThat(parse("○ 제출서류\n○ 신분증\n○ 심사하여 결정\n○ 선정 후 통장사본 제출")).as("다른 이야기로 넘어가면 끝낸다").containsExactly("신분증 사본 필수");
    }

    @Test
    void 제목_앞에_적은_조건은_그_서류에만_붙인다() {
        assertThat(parse("- 구비서류 : 신분증\n- 미성년자의 경우 구비서류 : 가족관계증명서"))
                .containsExactly("신분증 사본 필수", "가족관계증명서 조건부 <미성년자의 경우>");
        assertThat(parse("외국인 제출서류 : 혼인관계증명서, 통장사본")).containsExactly("혼인관계증명서 조건부 <외국인>", "통장 사본 조건부 <외국인>");
        assertThat(parse("- 구비서류 : 신분증\n- 사망위로금 신청 시 구비서류 : 가족관계증명서"))
                .containsExactly("신분증 사본 필수", "가족관계증명서 조건부 <사망위로금 신청 시>");
        assertThat(parse("- 신청 시 구비서류 : 신분증\n- 구비서류 : 통장사본")).as("누구나 하는 신청은 조건이 아니다")
                .containsExactly("신분증 사본 필수", "통장 사본 필수");
        assertThat(parse("본인 외 대리신청 시 구비서류 : 가족관계증명서")).containsExactly("가족관계증명서 조건부 <본인 외 대리신청 시>");
        assertThat(parse("대리점 방문 구비서류 : 신분증")).as("'대리점'은 대리 신청이 아니다").containsExactly("신분증 사본 필수");
    }

    @Test
    void 윗줄_제목에_적은_조건도_서류에_붙인다() {
        assertThat(parse("○ 본인 신청\n - 구비서류 : 신분증\n○ 법정대리인 신청\n - 구비서류 : 위임장, 가족관계증명서"))
                .containsExactly("신분증 사본 필수", "가족관계증명서 조건부 <법정대리인 신청>", "그 밖의 서류 조건부 <법정대리인 신청: 위임장>");
        for (String title : List.of("위임 신청", "미성년자", "대리 신청(본인 외)")) {
            assertThat(parse("○ " + title + "\n - 구비서류 : 가족관계증명서")).as(title).containsExactly("가족관계증명서 조건부 <" + title + ">");
        }
        assertThat(parse("○ 본인 또는 대리인 신청\n - 구비서류 : 신분증")).as("누구나 하는 신청").containsExactly("신분증 사본 필수");
    }

    @Test
    void 지참하라는_말_앞에_적은_대상은_서류에_붙인다() {
        assertThat(parse("○ 장애인 : 장애인증명서 지참\n○ 신혼부부 : 혼인관계증명서 지참"))
                .containsExactly("장애인증명서 조건부 <장애인>", "혼인관계증명서 조건부 <신혼부부>");
        assertThat(parse("대학생 : 재학증명서 지참 후 방문")).containsExactly("재학증명서 조건부 <대학생>");
        assertThat(parse("외국인(혼인관계증명서 지참)")).containsExactly("혼인관계증명서 조건부 <외국인>");
        assertThat(parse("장애인은 주민센터에 방문 신청(신분증 지참)")).as("신청 방법 전체는 조건이 아니다").containsExactly("신분증 사본 필수");
    }

    @Test
    void 내지_않아도_된다고_적은_서류는_넣지_않는다() {
        assertThat(parse("온라인 신청(신분증 지참 불필요)")).isEmpty();
        assertThat(parse("통장사본은 첨부하지 않아도 됩니다")).isEmpty();
        assertThat(parse("신분증 지참 생략 가능, 통장사본 지참")).containsExactly("통장 사본 필수");
        assertThat(DocumentTextParser.parse(null, "제출 불필요 서류 : 주민등록등본")).as("공무원이 확인하는 서류다")
                .extracting(ParsedDocument::name, ParsedDocument::govCheck).containsExactly(tuple("주민등록등본", true));
    }

    @Test
    void 제목_바로_뒤_괄호에_적은_서류도_읽는다() {
        assertThat(parse("○ 방문 신청 구비서류(신분증, 통장사본)\n○ 접수처 : 주민센터")).containsExactly("신분증 사본 필수", "통장 사본 필수");
        assertThat(parse("구비서류(신분증, 등본)\n - 통장사본")).containsExactly("신분증 사본 필수", "주민등록등본 필수", "통장 사본 필수");
        assertThat(parse("제출서류(원본) : 신분증, 통장사본")).as("서류의 모양을 적은 괄호").containsExactly("신분증 사본 필수", "통장 사본 필수");
    }

    @Test
    void 서류를_설명하는_괄호나_화살표에서_목록을_끊지_않는다() {
        assertThat(parse("구비서류 : 신청서(접수처: 주민센터 비치), 신분증, 통장사본"))
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "그 밖의 서류 조건부 <신청서(접수처: 주민센터 비치)>");
        assertThat(parse("제출서류 : 임대차계약서(계약기간: 1년 이상), 통장사본, 신분증"))
                .containsExactly("임대차계약서 사본 필수", "통장 사본 필수", "신분증 사본 필수");
        assertThat(parse("구비서류 : 신분증 → 주민등록증 또는 운전면허증, 통장사본")).contains("통장 사본 필수").anyMatch(document -> document.startsWith("신분증 사본"));
        assertThat(parse("구비서류 : 신분증 → 접수 → 통장사본 확인 후 지급")).as("서류가 아닌 다음 단계").containsExactly("신분증 사본 필수");
    }

    @Test
    void 제목_아래_서류가_있어도_지참하라고_적은_서류를_더한다() {
        assertThat(parse("○ 제출서류 : 신청서\n○ 신분증, 통장사본 지참하여 방문 신청"))
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "그 밖의 서류 조건부 <신청서>");
        assertThat(parse("2. 방문신청 (부모 또는 보호자 신청, 신분증 지참)\n  - 신청인 제출 서류(필요 시)\n   가. 취학유예 확인서"))
                .contains("신분증 사본 필수");
        assertThat(parse("○ 제출서류 : 지원신청서, 산모수첩\n○ 산모수첩, 신분증 지참하여 방문")).as("이미 있는 서류는 다시 적지 않는다")
                .containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <지원신청서, 산모수첩>");
    }

    @Test
    void 다른_곳을_보라는_정책은_신청_방법_글의_서류가_전부인_것처럼_보여주지_않는다() {
        List<ParsedDocument> documents = DocumentTextParser.parse("☞ 자세한 내용은 붙임파일을 확인해주시기 바랍니다.", "○ 방문 신청\n※ 실물 신분증 지참 필요");

        assertThat(documents).extracting(ParsedDocument::name, ParsedDocument::needsAgencyCheck, ParsedDocument::conditionText)
                .containsExactly(tuple("신분증 사본", true, null), tuple("그 밖의 서류", true, "자세한 내용은 붙임파일을 확인해주시기 바랍니다."));
        assertThat(DocumentTextParser.parse("해당 사업 공고 참조\n\n[담당 공무원이 확인하는 서류]\n해당 사업 공고 참조\n\n[본인 확인이 필요한 서류]\n해당없음", "구비서류 : 신분증"))
                .as("같은 말은 한 번만, '해당없음'은 빼고").extracting(ParsedDocument::conditionText).containsExactly(null, "해당 사업 공고 참조");
        assertThat(DocumentTextParser.parse("공고문 참조", "구비서류 : 신청서, 신분증")).extracting(ParsedDocument::name, ParsedDocument::needsAgencyCheck, ParsedDocument::conditionText)
                .containsExactly(tuple("신분증 사본", true, null), tuple("그 밖의 서류", true, "신청서"));
        assertThat(DocumentTextParser.parse("해당없음", "구비서류 : 신분증")).as("다른 곳을 가리키지 않으면 그대로").extracting(ParsedDocument::needsAgencyCheck).containsExactly(false);
    }

    @Test
    void 줄바꿈_없이_이어진_대리신청_제목_앞의_서류를_잃지_않는다() {
        assertThat(parse("구비서류 : 신분증, 통장사본 대리신청 시 제출서류 : 위임장, 가족관계증명서"))
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "가족관계증명서 조건부 <대리신청 시>", "그 밖의 서류 조건부 <대리신청 시: 위임장>");
        assertThat(parse("참전명예수당 신청 시 제출서류 : 신분증, 통장사본 사망위로금 신청 시 제출서류 : 가족관계증명서"))
                .containsExactly("신분증 사본 조건부 <참전명예수당 신청 시>", "통장 사본 조건부 <참전명예수당 신청 시>", "가족관계증명서 조건부 <사망위로금 신청 시>");
    }

    @Test
    void 제출_후에_이어_적은_서류도_읽는다() {
        assertThat(parse("구비서류 : 신청서 작성 제출 후 신분증 및 통장사본 제출"))
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "그 밖의 서류 조건부 <신청서>");
        assertThat(parse("제출서류 : 신분증을 지참하여 통장사본과 함께 제출")).containsExactly("신분증 사본 필수", "통장 사본 필수");
    }

    @Test
    void 기관이_내는_서류의_제목은_건너뛴다() {
        assertThat(parse("○ 의료기관 제출서류 : 청구서, 진료기록부, 통장사본")).isEmpty();
        assertThat(parse("○ 제출서류(의료기관) : 청구서, 통장사본\n○ 신청인 제출서류 : 신분증")).containsExactly("신분증 사본 필수");
        assertThat(parse("○ 의료기관 방문 시 구비서류 : 신분증")).as("신청인이 가져가는 서류").anyMatch(document -> document.startsWith("신분증 사본"));
    }

    @Test
    void 실제_글에서_앞뒤의_다른_말이_서류에_섞이지_않는다() {
        assertThat(parse("제출서류 : 통장사본, 입학준비금 납부영수증 → 경우에 따라 추가서류 요구할 수 있음       ※ 통장 사본은 부 또는 모의 통장, 아동본인 통장"))
                .as("화살표 뒤의 안내와 '※' 뒤의 서류는 다른 말이다").containsExactly("통장 사본 필수", "그 밖의 서류 조건부 <입학준비금 납부영수증>");
        assertThat(parse("1. 행려사망자 장제비 지원: - 제출 서류: 사망진단서(시체검안서), 신원 확인 관련 서류 등2. 행려자 귀향구호 사업: - 신청 절차: 구청 방문 → 상담 및 확인 - 제출 서류: 귀향구호 신청서, 신분증(보유 시) 등"))
                .as("목록 끝에 붙은 다음 제목은 뗀다").containsExactly("신분증 사본 조건부 <보유 시>", "그 밖의 서류 조건부 <사망진단서(시체검안서), 신원 확인 관련 서류, 귀향구호 신청서>");
        assertThat(parse("- 신청서 제출(읍면사무소) / 신분증, 참전유공자확인증 및 통장사본 지참")).as("신청서를 내라는 말은 가져올 서류가 아니다")
                .containsExactly("신분증 사본 필수", "통장 사본 필수", "그 밖의 서류 조건부 <참전유공자확인증>");
        assertThat(parse("o 첨부서류 : 화장증명서\no 읍면 확인사항 : 신청서 확인\n     - 행정정보공동이용(초본)을 통한 거주기간 확인 및 서류 첨부")).as("공무원이 확인하는 일이다")
                .containsExactly("그 밖의 서류 조건부 <화장증명서>");
        assertThat(parse("방문신청 (보호자 신청, 신분증 지참)\n  - 신청인 제출 서류(필요 시)\n   가. 취학유예 증명서\n   나. 연장보육형 자격사유 및 제출서류\n     ‧ 고용(근로)확인서"))
                .as("다음 제목의 앞말이 조건으로 남지 않는다").containsExactly("신분증 사본 필수", "그 밖의 서류 조건부 <취학유예 증명서, 고용(근로)확인서>");
    }

    @Test
    void 모든_서류의_유효기간은_다른_제목_아래의_서류에도_걸린다() {
        List<ParsedDocument> documents = DocumentTextParser.parse("", "- 구비서류 : 주민등록등본, 신분증\n- 대리 신청 시 구비서류 : 가족관계증명서\n※ 모든 서류는 1개월 이내 발급분");
        assertThat(documents).extracting(ParsedDocument::name, ParsedDocument::validityText)
                .containsExactly(tuple("주민등록등본", "1개월 이내 발급분"), tuple("신분증 사본", null), tuple("가족관계증명서", "1개월 이내 발급분"));
    }

    @Test
    void 괄호로_적은_큰_제목마다_다른_서류는_그_제목의_서류다() {
        assertThat(parse("""
                <보훈 및 참전 명예수당>
                ○ 방문 신청
                 - 구비서류 : 국가유공자증, 통장사본

                <사망위로금>
                ○ 방문 신청
                 - 구비서류 : 통장사본, 사망확인서"""))
                .containsExactly("통장 사본 조건부 <보훈 및 참전 명예수당 / 사망위로금>",
                        "그 밖의 서류 조건부 <보훈 및 참전 명예수당: 국가유공자증 / 사망위로금: 사망확인서>");
        assertThat(parse("<신청방법>\n방문 신청\n - 구비서류 : 신분증\n<구비서류>\n - 통장사본")).as("안내 제목은 조건이 아니다")
                .containsExactly("신분증 사본 필수", "통장 사본 필수");
    }

    @ParameterizedTest
    @ValueSource(strings = {"구비서류 : ", "신분증 지참 ", "신분증, ", "제출서류", "신청방법 : ", "( ", "- ", "가", "지참", "서류(", "구비서류 1. ", "\n- 신분증", "\n대리 ", " - 신분증", "필요서류(※ ", "가. ",
            "구비서류 : (문의: ) ", "신분증/지참 ", "신분증/", "장애인: 신분증\n지참 ", "제출 후 신분증 ", "<가나>\n구비서류 : 신분증\n", "→ 신분증 ", "구비서류 : 신분증 → "})
    void 이상하게_긴_글도_금방_끝난다(String repeated) {
        String text = repeated.repeat(16_000);

        assertThatCode(() -> CompletableFuture.supplyAsync(() -> DocumentTextParser.parse(null, text)).get(10, TimeUnit.SECONDS))
                .doesNotThrowAnyException();
    }

    private static List<String> parse(String applyText) {
        return parse(null, applyText);
    }

    /** "이름 필수·선택·조건부 <조건>" */
    private static List<String> parse(String documentsText, String applyText) {
        return DocumentTextParser.parse(documentsText, applyText).stream()
                .map(document -> document.name() + " " + label(document.requirement())
                        + (document.conditionText() == null ? "" : " <" + document.conditionText() + ">"))
                .toList();
    }

    private static String label(DocumentRequirement requirement) {
        return switch (requirement) {
            case REQUIRED -> "필수";
            case OPTIONAL -> "선택";
            case CONDITIONAL -> "조건부";
        };
    }
}
