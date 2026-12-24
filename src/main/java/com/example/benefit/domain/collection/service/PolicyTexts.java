package com.example.benefit.domain.collection.service;

import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/**
 * 원천이 준 글을 화면에 그대로 보여줄 수 있게 다듬는다(DAT-01 정규화).
 * <ul>
 *   <li>HTML 표기를 글자로 푼다: {@code &quot;} → ", {@code &middot;} → ·. 링크의 {@code &amp;}도 &로 풀어야 제대로 열린다.</li>
 *   <li>한글·워드 문서에서 옮겨 온 글꼴 전용 기호(유니코드 사용자 영역)를 보통 글자로 바꾼다. 그 글꼴이 없는 화면에서는 빈 네모로 보인다.</li>
 *   <li>보이지 않는 제어 문자, 짝이 없는 이모지 반쪽(DB에 '?'로 저장된다), 줄 끝에 남은 역슬래시를 지운다.</li>
 *   <li>줄바꿈을 \n으로 맞추고 앞뒤·줄 끝 공백과 빈 줄 여럿을 정리한다.</li>
 * </ul>
 * 이 규칙을 고치면 이미 저장한 정책도 다음에 서버를 켤 때 따라 고쳐진다(PolicyTextStartupTidy).
 */
public final class PolicyTexts {

    private static final Pattern UNSEEN = Pattern.compile("[\\p{Cs}\\p{Cc}&&[^\\t\\n]]");
    private static final Pattern FONT_SYMBOL = Pattern.compile("\\p{Co}");
    /** 글꼴 전용 기호 가운데 뜻이 있거나 자주 나오는 Wingdings 기호. 나머지는 거의 다 줄머리 기호라 •로 바꾼다. */
    private static final Map<Integer, String> WINGDINGS = Map.of(0xF02A, "✉", 0xF06D, "❍", 0xF076, "◆", 0xF077, "◆",
            0xF09E, "·", 0xF0A0, "·", 0xF0E8, "→", 0xF0FE, "☑");
    private static final int WINGDINGS_ONE = 0xF081;
    private static final int WINGDINGS_TEN = 0xF08A;
    private static final Pattern LINE_END = Pattern.compile("[ \\t\\\\]+(?=\\n)");
    /** 글의 끝. 전각 공백 뒤에 숨은 역슬래시까지 한 번에 지워야 다시 다듬어도 결과가 같다. */
    private static final Pattern TEXT_END = Pattern.compile("[\\s\\p{Z}\\\\]+\\z");
    private static final Pattern MANY_NEWLINES = Pattern.compile("\\n{3,}");

    private PolicyTexts() {
    }

    /** 다시 다듬어도 결과가 같다. 남는 글이 없으면 null. */
    public static String tidy(String text) {
        if (text == null) {
            return null;
        }
        String tidy = decode(text);
        tidy = FONT_SYMBOL.matcher(tidy).replaceAll(symbol -> visible(symbol.group().codePointAt(0)));
        tidy = LINE_END.matcher(tidy).replaceAll("");
        tidy = TEXT_END.matcher(tidy).replaceAll("");
        tidy = MANY_NEWLINES.matcher(tidy).replaceAll("\n\n").strip();
        return tidy.isEmpty() ? null : tidy;
    }

    /** 여러 번 감싼 표기({@code &amp;amp;lsquo;})도 있어 더 풀 것이 없을 때까지 푼다. 풀 때마다 글이 짧아지므로 끝난다. */
    private static String decode(String text) {
        String decoded = visibleOnly(text);
        while (decoded.indexOf('&') >= 0) {
            // &apos;는 HTML 4에 없던 표기라 HtmlUtils가 풀지 않는다
            String next = visibleOnly(HtmlUtils.htmlUnescape(decoded).replace("&apos;", "'"));
            if (next.equals(decoded)) {
                break;
            }
            decoded = next;
        }
        return decoded;
    }

    private static String visibleOnly(String text) {
        String lines = text.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ');
        return UNSEEN.matcher(lines).replaceAll("");
    }

    private static String visible(int symbol) {
        if (symbol >= WINGDINGS_ONE && symbol <= WINGDINGS_TEN) {
            return String.valueOf((char) ('①' + symbol - WINGDINGS_ONE));
        }
        return WINGDINGS.getOrDefault(symbol, "•");
    }
}
