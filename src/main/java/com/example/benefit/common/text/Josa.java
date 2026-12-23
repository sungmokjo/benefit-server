package com.example.benefit.common.text;

/** 받침에 맞는 조사. 한글로 끝나지 않으면 '은(는)'처럼 둘 다 쓴다. */
public final class Josa {

    private Josa() {
    }

    /** 은/는 */
    public static String eunNeun(String word) {
        return word + pick(word, "은", "는");
    }

    /** 이/가 */
    public static String iGa(String word) {
        return word + pick(word, "이", "가");
    }

    /** 과/와 */
    public static String gwaWa(String word) {
        return word + pick(word, "과", "와");
    }

    /** 을/를 */
    public static String eulReul(String word) {
        return word + pick(word, "을", "를");
    }

    private static String pick(String word, String withFinal, String withoutFinal) {
        if (word == null || word.isEmpty()) {
            return withFinal + "(" + withoutFinal + ")";
        }
        char last = word.charAt(word.length() - 1);
        if (last < 0xAC00 || last > 0xD7A3) {
            return withFinal + "(" + withoutFinal + ")";
        }
        return (last - 0xAC00) % 28 == 0 ? withoutFinal : withFinal;
    }
}
