package com.example.benefit.privacy.export;

/** 내보내기 파일 형식 (API-023). */
public enum ExportFormat {
    JSON("application/json", "json"),
    CSV("text/csv", "csv");

    private final String contentType;
    private final String extension;

    ExportFormat(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }
}
