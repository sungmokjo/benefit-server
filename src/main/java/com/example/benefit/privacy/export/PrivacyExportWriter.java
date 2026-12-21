package com.example.benefit.privacy.export;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 내보내기 내용(Map·List·문자열·숫자로 된 트리)을 CSV로 쓴다. JSON은 JsonMapper가 쓴다.
 * CSV는 "항목,값" 두 열이고 항목은 점 경로(예: profile.BASIC.regionCode). 엑셀에서 한글이 깨지지 않게 BOM을 붙인다.
 * 값이 =,+,-,@로 시작하면 엑셀 수식으로 실행되지 않게 앞에 '를 붙인다.
 */
final class PrivacyExportWriter {

    private static final String BOM = "\uFEFF";

    private PrivacyExportWriter() {
    }

    static String toCsv(Object tree) {
        List<String[]> rows = new ArrayList<>();
        flatten("", tree, rows);
        StringBuilder sb = new StringBuilder(BOM).append("항목,값\r\n");
        for (String[] row : rows) {
            sb.append(cell(row[0])).append(',').append(cell(row[1])).append("\r\n");
        }
        return sb.toString();
    }

    private static void flatten(String path, Object node, List<String[]> rows) {
        if (node instanceof Map<?, ?> map) {
            if (map.isEmpty()) {
                rows.add(new String[]{path, ""});
            }
            map.forEach((k, v) -> flatten(path.isEmpty() ? String.valueOf(k) : path + "." + k, v, rows));
        } else if (node instanceof List<?> list) {
            if (list.isEmpty()) {
                rows.add(new String[]{path, ""});
            }
            for (int i = 0; i < list.size(); i++) {
                flatten(path + "[" + i + "]", list.get(i), rows);
            }
        } else {
            rows.add(new String[]{path, node == null ? "" : String.valueOf(node)});
        }
    }

    static String cell(String value) {
        String v = value;
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
