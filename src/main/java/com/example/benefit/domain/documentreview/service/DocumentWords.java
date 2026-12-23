package com.example.benefit.domain.documentreview.service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * AI에 서류 종류를 물을 때 보낼 낱말. 서류에는 이름·주소·연락처·금액이 함께 적혀 있어 글을 그대로 보내지 않고,
 * 여기 정해 둔 낱말 중 서류에 나온 것만 골라 보낸다. 목록에 없는 글자는 하나도 나가지 않는다.
 */
final class DocumentWords {

    private static final int MAX_WORDS = 40;

    private static final Pattern WORDS = Pattern.compile(Stream.of(
                    // 문서 종류
                    "증명서", "증명원", "증명", "확인서", "확인증", "확인원", "계약서", "통지서", "고지서", "안내문", "영수증", "명세서",
                    "내역서", "내역", "신청서", "신고서", "진단서", "소견서", "추천서", "동의서", "서약서", "자기소개서", "등본", "초본",
                    "사본", "원부", "대장", "등록증", "면허증", "자격증", "학생증", "수첩", "통장",
                    // 신분·가족
                    "주민등록", "가족관계", "혼인관계", "기본증명", "입양관계", "세대주", "세대원", "신분증", "여권",
                    // 소득·세금·보험
                    "사업자등록", "소득금액", "소득", "원천징수", "근로소득", "사업소득", "종합소득세", "지방세", "재산세", "납세", "과세",
                    "세액", "건강보험", "장기요양", "국민연금", "고용보험", "산재보험", "보험료", "피보험", "자격득실", "납부", "완납",
                    // 학교·일
                    "재학", "재적", "휴학", "졸업예정", "졸업", "수료", "성적", "학점", "평점", "등록금", "장학", "학교", "학과", "학년",
                    "재직", "경력", "퇴직", "근로계약", "급여", "임금", "실업급여",
                    // 집·돈
                    "임대차", "임대인", "임차인", "임대료", "보증금", "월세", "전세", "차임", "부동산", "등기", "이체", "송금", "입금",
                    "출금", "거래", "예금", "계좌", "은행",
                    // 건강·복지·병역
                    "진단", "병명", "의료기관", "장애인", "기초생활", "수급자", "차상위", "한부모", "다자녀", "임신", "출산", "병역", "군복무")
            .sorted(Comparator.comparingInt(String::length).reversed())
            .collect(Collectors.joining("|")));

    /** 건강에 관한 낱말(민감정보). */
    private static final Set<String> HEALTH_WORDS =
            Set.of("진단서", "진단", "소견서", "병명", "의료기관", "장애인", "임신", "출산");

    private DocumentWords() {
    }

    /** text에 나온 낱말(나온 순서, 겹치지 않게). */
    static List<String> in(String text) {
        return WORDS.matcher(DocumentTitles.squash(text)).results()
                .map(MatchResult::group)
                .distinct()
                .limit(MAX_WORDS)
                .toList();
    }

    static boolean aboutHealth(List<String> words) {
        return words.stream().anyMatch(HEALTH_WORDS::contains);
    }
}
