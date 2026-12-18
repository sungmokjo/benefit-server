package com.example.benefit.global.error;

public record FieldErrorDetail(String field, String reason, String message) {

    public static final String REQUIRED = "REQUIRED";
    public static final String RANGE = "RANGE";
    public static final String FORMAT = "FORMAT";
    public static final String DUPLICATE = "DUPLICATE";
}
