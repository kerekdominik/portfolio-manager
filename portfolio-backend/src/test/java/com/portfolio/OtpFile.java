package com.portfolio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Builds an invented statement in the shape of OTP's Excel export: a block on top, then the table, newest row first. */
public class OtpFile {

    public static final List<String> HEADER = List.of("Számlaszám", "Ellenoldali számlaszám", "Ellenoldali név",
            "Forgalom típusa", "Közlemény", "Tranzakció kategória", "Banki azonosító", "Tranzakció időpontja",
            "Könyvelés dátuma", "Összeg", "Devizanem");
    public static final String CARD = "VÁSÁRLÁS KÁRTYÁVAL";

    private final List<List<String>> rows = new ArrayList<>();
    private final Map<String, String> entries = new LinkedHashMap<>();
    private String account = "1177300011112222";
    private String lastDay = "2026-12-10";
    private String exported = "2026-12-10";
    private String filter = "dátumtól: 2026-12-01\ndátumig: 2026-12-10";
    private String currency = "HUF";
    private List<String> header = HEADER;

    public OtpFile account(String number) {
        account = number;
        return this;
    }

    public OtpFile lastDay(String day) {
        lastDay = day;
        exported = day;
        return this;
    }

    public OtpFile exported(String day) {
        exported = day;
        return this;
    }

    public OtpFile filter(String text) {
        filter = text;
        return this;
    }

    public OtpFile currency(String code) {
        currency = code;
        return this;
    }

    public OtpFile header(List<String> columns) {
        header = columns;
        return this;
    }

    /** Another file in the package. */
    public OtpFile entry(String name, String content) {
        entries.put(name, content);
        return this;
    }

    public OtpFile row(String id, String day, String type, String name, String amount) {
        return row(id, day + " 10:00:00", day, type, name, "", "", amount);
    }

    /** Rows are added in the order of the file. */
    public OtpFile row(String id, String time, String booked, String type, String name, String partnerAccount,
                       String message, String amount) {
        rows.add(List.of(account, partnerAccount, name, type, message, "Egyéb", id, time, booked, amount, currency));
        return this;
    }

    public byte[] bytes() {
        List<String> strings = new ArrayList<>();
        StringBuilder sheet = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
        line(sheet, strings, 1, List.of("Számlatörténet"));
        line(sheet, strings, 3, List.of("Számlaszám", "[" + account + "]"));
        line(sheet, strings, 4, List.of("Lekérdezés időpontja", exported + " 12:00:00"));
        line(sheet, strings, 5, List.of("Lekérdezés kezdete", "2026-12-01"));
        line(sheet, strings, 6, List.of("Lekérdezés vége", lastDay));
        line(sheet, strings, 7, List.of("Szűrési feltétel", filter));
        line(sheet, strings, 15, header);
        for (int i = 0; i < rows.size(); i++) {
            line(sheet, strings, 16 + i, rows.get(i));
        }
        sheet.append("</sheetData></worksheet>");
        StringBuilder shared = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
        strings.forEach(text -> shared.append("<si><t>").append(escaped(text)).append("</t></si>"));
        Map<String, String> all = new LinkedHashMap<>();
        all.put("[Content_Types].xml", "<Types/>");
        all.put("xl/sharedStrings.xml", shared.append("</sst>").toString());
        all.put("xl/worksheets/sheet1.xml", sheet.toString());
        all.putAll(entries);
        return zip(all);
    }

    private static void line(StringBuilder sheet, List<String> strings, int number, List<String> cells) {
        sheet.append("<row r=\"").append(number).append("\">");
        for (int i = 0; i < cells.size(); i++) {
            String place = "ABCDEFGHIJKLMNO".charAt(i) + String.valueOf(number);
            if (i == 9 && number > 15) {
                sheet.append("<c r=\"%s\" t=\"n\"><v>%s</v></c>".formatted(place, cells.get(i)));
            } else {
                strings.add(cells.get(i));
                sheet.append("<c r=\"%s\" t=\"s\"><v>%d</v></c>".formatted(place, strings.size() - 1));
            }
        }
        sheet.append("</row>");
    }

    private static String escaped(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;");
    }

    public static byte[] zip(Map<String, String> entries) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }
}
