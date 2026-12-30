package com.portfolio.service.impl;

import java.util.ArrayList;
import java.util.List;

/** Reads comma separated values, where a quoted value can hold commas, line ends and doubled quotes. */
final class CsvReader {

    private final String text;
    private final List<List<String>> records = new ArrayList<>();
    private List<String> fields = new ArrayList<>();
    private final StringBuilder field = new StringBuilder();
    private boolean quoted;

    private CsvReader(String text) {
        this.text = text;
    }

    /** @return the records without blank lines */
    static List<List<String>> read(String text) {
        return new CsvReader(text).read();
    }

    private List<List<String>> read() {
        int position = 0;
        while (position < text.length()) {
            position += quoted ? readQuoted(position) : readPlain(position);
        }
        endRecord();
        return records;
    }

    /** @return how many characters were used */
    private int readQuoted(int position) {
        char next = text.charAt(position);
        if (next != '"') {
            field.append(next);
            return 1;
        }
        if (position + 1 < text.length() && text.charAt(position + 1) == '"') {
            field.append('"');
            return 2;
        }
        quoted = false;
        return 1;
    }

    private int readPlain(int position) {
        char next = text.charAt(position);
        switch (next) {
            case '"' -> quoted = true;
            case ',' -> endField();
            case '\n' -> endRecord();
            case '\r' -> { /* part of a Windows line end */ }
            default -> field.append(next);
        }
        return 1;
    }

    private void endField() {
        fields.add(field.toString());
        field.setLength(0);
    }

    private void endRecord() {
        endField();
        if (fields.size() > 1 || !fields.get(0).isBlank()) {
            records.add(fields);
        }
        fields = new ArrayList<>();
    }
}
