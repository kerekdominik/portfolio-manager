package com.portfolio.service.impl;

import com.portfolio.exception.InvalidStatementException;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads the values in the first sheet of an Excel file (.xlsx). Formulas, links, macros and everything outside the file
 * are ignored.
 */
final class ExcelReader {

    private static final String STRINGS = "xl/sharedStrings.xml";
    private static final String SHEET = "xl/worksheets/sheet1.xml";
    /** A file under the upload limit can unpack to a thousand times its size. */
    private static final int MOST_UNPACKED_BYTES = 20_000_000;
    private static final int MOST_COLUMNS = 100;
    private static final int MOST_ROWS = 50_000;
    private static final String TOO_LARGE = "The Excel file is too large when unpacked";

    /**
     * @param number as Excel shows it
     * @param cells  from column A, empty where the file has nothing
     */
    record Row(int number, List<String> cells) {

        String cell(int column) {
            return column < cells.size() ? cells.get(column) : "";
        }

        /** Without the content, so that it cannot get into a log. */
        @Override
        public String toString() {
            return "Row " + number;
        }
    }

    private ExcelReader() {
    }

    static boolean isPackage(byte[] file) {
        return file.length > 1 && file[0] == 'P' && file[1] == 'K';
    }

    static List<Row> read(byte[] file) {
        try {
            Map<String, byte[]> parts = unpack(file);
            if (!parts.containsKey(SHEET)) {
                throw new InvalidStatementException(Statement.UNKNOWN);
            }
            List<String> strings = parts.containsKey(STRINGS) ? strings(parts.get(STRINGS)) : List.of();
            return rows(parts.get(SHEET), strings);
        } catch (IOException | XMLStreamException | IndexOutOfBoundsException | IllegalArgumentException e) {
            // the cause can quote the file, so it is left out on purpose
            throw new InvalidStatementException(Statement.UNKNOWN);
        }
    }

    /** Everything is unpacked to count it, but only the two parts that are read are kept. */
    private static Map<String, byte[]> unpack(byte[] file) throws IOException {
        Map<String, byte[]> parts = new HashMap<>();
        long unpacked = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                boolean wanted = entry.getName().equals(STRINGS) || entry.getName().equals(SHEET);
                ByteArrayOutputStream content = new ByteArrayOutputStream();
                for (int read = zip.read(buffer); read >= 0; read = zip.read(buffer)) {
                    unpacked += read;
                    if (unpacked > MOST_UNPACKED_BYTES) {
                        throw new InvalidStatementException(TOO_LARGE);
                    }
                    if (wanted) {
                        content.write(buffer, 0, read);
                    }
                }
                if (wanted) {
                    parts.put(entry.getName(), content.toByteArray());
                }
            }
        }
        return parts;
    }

    private static XMLStreamReader xml(byte[] part) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        // without these a file could make the server read its own files or other addresses
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory.createXMLStreamReader(new ByteArrayInputStream(part));
    }

    private static List<String> strings(byte[] part) throws XMLStreamException {
        List<String> strings = new ArrayList<>();
        XMLStreamReader xml = xml(part);
        while (xml.hasNext()) {
            if (xml.next() == XMLStreamConstants.START_ELEMENT && xml.getLocalName().equals("si")) {
                strings.add(text(xml, "si"));
            }
        }
        return strings;
    }

    /** The text of an element, which can be in several pieces with their own format. */
    private static String text(XMLStreamReader xml, String element) throws XMLStreamException {
        StringBuilder text = new StringBuilder();
        while (!(xml.next() == XMLStreamConstants.END_ELEMENT && xml.getLocalName().equals(element))) {
            if (xml.isStartElement() && xml.getLocalName().equals("t")) {
                text.append(xml.getElementText());
            }
        }
        return text.toString();
    }

    private static List<Row> rows(byte[] part, List<String> strings) throws XMLStreamException {
        List<Row> rows = new ArrayList<>();
        XMLStreamReader xml = xml(part);
        while (xml.hasNext()) {
            boolean starts = xml.next() == XMLStreamConstants.START_ELEMENT;
            if (starts && xml.getLocalName().equals("row")) {
                if (rows.size() == MOST_ROWS) {
                    throw new InvalidStatementException(TOO_LARGE);
                }
                rows.add(new Row(Integer.parseInt(xml.getAttributeValue(null, "r")), new ArrayList<>()));
            } else if (starts && xml.getLocalName().equals("c")) {
                addCell(xml, strings, rows.get(rows.size() - 1).cells());
            }
        }
        return rows;
    }

    private static void addCell(XMLStreamReader xml, List<String> strings, List<String> cells) throws XMLStreamException {
        String place = xml.getAttributeValue(null, "r");
        // a cell without a place comes right after the one before
        int column = place == null ? cells.size() : column(place);
        while (cells.size() < column) {
            cells.add("");
        }
        cells.add(value(xml, strings));
    }

    /** @param place such as B12 */
    private static int column(String place) {
        int column = 0;
        for (int i = 0; i < place.length() && Character.isLetter(place.charAt(i)); i++) {
            column = column * 26 + place.charAt(i) - 'A' + 1;
        }
        if (column < 1 || column > MOST_COLUMNS) {
            throw new IllegalArgumentException();
        }
        return column - 1;
    }

    private static String value(XMLStreamReader xml, List<String> strings) throws XMLStreamException {
        boolean shared = "s".equals(xml.getAttributeValue(null, "t"));
        String value = "";
        while (!(xml.next() == XMLStreamConstants.END_ELEMENT && xml.getLocalName().equals("c"))) {
            if (xml.isStartElement() && xml.getLocalName().equals("v")) {
                value = xml.getElementText();
            } else if (xml.isStartElement() && xml.getLocalName().equals("is")) {
                value = text(xml, "is");
            }
        }
        return shared && !value.isEmpty() ? strings.get(Integer.parseInt(value)) : value;
    }
}
