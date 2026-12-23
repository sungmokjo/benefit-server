package com.example.benefit.domain.eligibility.service;

import java.util.List;

/** 규칙 파일이 형식에 맞지 않는다. 한 번에 고칠 수 있게 문제를 모두 담는다. */
class RuleFileException extends RuntimeException {

    private final List<String> problems;

    RuleFileException(String fileName, List<String> problems) {
        super(fileName + ": " + String.join(" / ", problems));
        this.problems = List.copyOf(problems);
    }

    List<String> problems() {
        return problems;
    }
}
