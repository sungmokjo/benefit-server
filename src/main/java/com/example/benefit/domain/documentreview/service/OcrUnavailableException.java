package com.example.benefit.domain.documentreview.service;

public class OcrUnavailableException extends RuntimeException {

    public OcrUnavailableException(String message) {
        super(message);
    }
}
