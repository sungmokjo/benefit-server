package com.example.benefit.domain.document.parser;

import java.util.ArrayList;
import java.util.List;

/** 한 줄의 괄호 짝. 짝이 맞지 않는 괄호는 그냥 글자로 본다(원문에는 닫지 않은 괄호가 많다). */
final class Brackets {

    private static final String OPEN = "([{<〈《【〔（［「『";
    private static final String CLOSE = ")]}>〉》】〕）］」』";

    /** 괄호를 포함한 구간 [start, end) */
    record Span(int start, int end) {

        String inside(String text) {
            return text.substring(start + 1, end - 1).strip();
        }
    }

    private final int[] depth;
    private final List<Span> outermost = new ArrayList<>();

    Brackets(String text) {
        depth = new int[text.length()];
        List<Integer> open = new ArrayList<>();
        for (int i = 0; i < text.length(); i++) {
            if (OPEN.indexOf(text.charAt(i)) >= 0) {
                open.add(i);
                continue;
            }
            int type = CLOSE.indexOf(text.charAt(i));
            for (int k = open.size() - 1; type >= 0 && k >= 0; k--) {
                if (OPEN.indexOf(text.charAt(open.get(k))) == type) {
                    addPair(open.get(k), i + 1);
                    open.subList(k, open.size()).clear();
                    break;
                }
            }
        }
    }

    private void addPair(int start, int end) {
        for (int i = start; i < end; i++) {
            depth[i]++;
        }
        outermost.removeIf(span -> span.start() > start);
        outermost.add(new Span(start, end));
    }

    /** 괄호 밖의 글자인지. 괄호 글자 자신은 안쪽으로 본다. */
    boolean isOutside(int index) {
        return depth[index] == 0;
    }

    /** 가장 바깥 괄호들. 앞에서부터. */
    List<Span> outermost() {
        return outermost;
    }

    /** 괄호와 그 안의 글을 뺀 글. */
    static String removeFrom(String text) {
        Brackets brackets = new Brackets(text);
        StringBuilder outside = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            if (brackets.isOutside(i)) {
                outside.append(text.charAt(i));
            }
        }
        return outside.toString();
    }
}
