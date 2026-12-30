package com.portfolio.service.impl;

import com.portfolio.OtpFile;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** All statements here are invented. */
class OtpParserTest {

    private static final String UNKNOWN = "This is not a statement from Revolut (CSV) or OTP (Excel)";

    private static String refusal(byte[] file) {
        return assertThrows(InvalidStatementException.class, () -> OtpParser.parse(file)).getMessage();
    }

    private static OtpFile coffee() {
        return new OtpFile().row("100000000000000001", "2026-12-02", OtpFile.CARD, "Bean Cafe", "-900.0");
    }

    private static StatementRow only(OtpFile file) {
        List<StatementRow> rows = OtpParser.parse(file.bytes()).rows();
        assertEquals(1, rows.size());
        return rows.get(0);
    }

    @Test
    void testReadsTheRowsOldestFirst() {
        Statement statement = OtpParser.parse(new OtpFile()
                .row("100000000000000002", "2026-12-03 09:15:30", "2026-12-04", "AZONNALI FIZETÉS", "Invented Person",
                        "117730009999888800000000", "for the flat", "1.25E7")
                .row("100000000000000001", "2026-12-02", OtpFile.CARD, "Bean Cafe", "-900.5").bytes());

        assertEquals(Bank.OTP, statement.bank());
        assertEquals("1177300011112222", statement.accountNumber());
        assertEquals(LocalDate.of(2026, 12, 10), statement.lastDay());
        assertFalse(statement.dayOver());
        assertFalse(statement.rowsMayBeMissing());
        StatementRow card = statement.rows().get(0);
        assertEquals(TransactionKind.CARD, card.kind());
        assertEquals("Bean Cafe", card.description());
        assertEquals(0, new BigDecimal("-900.50").compareTo(card.amount()));
        assertEquals(0, card.fee().signum());
        assertNull(card.balance());
        assertEquals("100000000000000001", card.bankId());
        StatementRow transfer = statement.rows().get(1);
        assertEquals(TransactionKind.TRANSFER, transfer.kind());
        // double notation is what Excel files have from ten million up
        assertEquals(0, new BigDecimal("12500000").compareTo(transfer.amount()));
        assertEquals(LocalDateTime.of(2026, 12, 3, 9, 15, 30), transfer.startedAt());
        assertEquals(LocalDateTime.of(2026, 12, 4, 0, 0), transfer.completedAt());
        // the last eight digits of an account number can be left out when they are zeros
        assertEquals("1177300099998888", transfer.description());
        assertEquals("AZONNALI FIZETÉS · Invented Person · for the flat", transfer.shown());
    }

    @Test
    void testTellsKindsApart() {
        for (Map.Entry<String, TransactionKind> type : Map.of(
                OtpFile.CARD, TransactionKind.CARD,
                "KÉSZPÉNZFELVÉT ATM-BŐL", TransactionKind.CASH,
                "KP.FELVÉT/-BEFIZ. DÍJA", TransactionKind.FEE,
                "OTPdirekt  ÜZENETDÍJ", TransactionKind.FEE,
                "ESETI MEGBÍZÁSOK KÖLTSÉGE", TransactionKind.FEE,
                "KAMATJÓVÁÍRÁS", TransactionKind.INTEREST,
                "NAPKÖZBENI ÁTUTALÁS (CSOPORTOS)", TransactionKind.TRANSFER,
                "SOMETHING NEW", TransactionKind.TRANSFER).entrySet()) {
            assertEquals(type.getValue(), only(new OtpFile().row("1", "2026-12-02", type.getKey(), "X", "-1.0")).kind(),
                    type.getKey());
        }
    }

    @Test
    void testLeavesCardNumbersOutOfTheShop() {
        assertEquals("REVOLUT", only(new OtpFile().row("1", "2026-12-02", OtpFile.CARD, "REVOLUT**1234*", "-1.0")).description());
        assertEquals("Shop", only(new OtpFile().row("1", "2026-12-02", OtpFile.CARD, "Shop 4000123412341234", "-1.0")).description());
        assertEquals("SumUp *RAIN COFFEE 12", only(new OtpFile().row("1", "2026-12-02", OtpFile.CARD, "SumUp *RAIN COFFEE 12", "-1.0")).description());
    }

    @Test
    void testNoticesAFilterForMoreThanDates() {
        assertTrue(OtpParser.parse(coffee().filter("dátumtól: 2026-12-01\ndátumig: 2026-12-10\nösszegtől: 5000").bytes()).rowsMayBeMissing());
        assertFalse(OtpParser.parse(coffee().filter("").bytes()).rowsMayBeMissing());
    }

    @Test
    void testKnowsThatTheLastDayWasOver() {
        assertTrue(OtpParser.parse(coffee().exported("2026-12-11").bytes()).dayOver());
    }

    @Test
    void testAPeriodInTheFutureEndsOnTheDayOfTheExport() {
        assertEquals(LocalDate.of(2026, 12, 7), OtpParser.parse(coffee().lastDay("2026-12-31").exported("2026-12-07").bytes()).lastDay());
    }

    @Test
    void testRefusesWhatItCannotUse() {
        assertEquals("Only HUF statements of OTP are supported", refusal(coffee().currency("EUR")
                .row("2", "2026-12-02", OtpFile.CARD, "Shop", "-1.0").bytes()));
        assertEquals("The statement has more than one account", refusal(coffee().account("1177300033334444")
                .row("2", "2026-12-02", OtpFile.CARD, "Shop", "-1.0").bytes()));
        assertEquals(UNKNOWN, refusal(new OtpFile().account("").row("1", "2026-12-02", OtpFile.CARD, "Shop", "-1.0").bytes()));
        assertEquals("The statement has no transactions", refusal(new OtpFile().bytes()));
        assertEquals(UNKNOWN, refusal(coffee().header(List.of("Számlaszám", "Összeg")).bytes()));
        assertEquals(UNKNOWN, refusal(OtpFile.zip(Map.of("some.txt", "text"))));
        assertEquals(UNKNOWN, refusal("PK not a package".getBytes()));
        assertEquals("Row 17 of the statement cannot be read",
                refusal(coffee().row("2", "2026-12-02", OtpFile.CARD, "Shop", "many").bytes()));
        assertEquals("Row 17 of the statement cannot be read",
                refusal(coffee().row("", "2026-12-02", OtpFile.CARD, "Shop", "-1.0").bytes()));
        assertEquals("Row 17 of the statement cannot be read",
                refusal(coffee().row("2", "2.12.2026", OtpFile.CARD, "Shop", "-1.0").bytes()));
    }

    @Test
    void testStopsUnpackingAtTheLimit() {
        assertEquals("The Excel file is too large when unpacked", refusal(coffee().entry("xl/media/big", "0".repeat(21_000_000)).bytes()));
    }

    @Test
    void testReadsCellsWithoutAPlaceInOrder() {
        String sheet = "<worksheet><sheetData><row r=\"1\"><c><v>1</v></c><c r=\"C1\"><v>3</v></c><c><v>4</v></c></row></sheetData></worksheet>";
        assertEquals(List.of(new ExcelReader.Row(1, List.of("1", "", "3", "4"))),
                ExcelReader.read(OtpFile.zip(Map.of("xl/worksheets/sheet1.xml", sheet))));
    }

    @Test
    void testRefusesTooManyRows() {
        String sheet = "<worksheet><sheetData>" + "<row r=\"1\"/>".repeat(50_001) + "</sheetData></worksheet>";
        assertEquals("The Excel file is too large when unpacked", refusal(OtpFile.zip(Map.of("xl/worksheets/sheet1.xml", sheet))));
    }

    @Test
    void testIgnoresFormulasAndOutsideContent() {
        String sheet = """
                <?xml version="1.0"?><!DOCTYPE worksheet [<!ENTITY secret SYSTEM "file:///etc/hostname">]>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1">
                <c r="A1" t="inlineStr"><is><t>&secret;</t></is></c></row></sheetData></worksheet>""";
        assertEquals(UNKNOWN, refusal(OtpFile.zip(Map.of("xl/worksheets/sheet1.xml", sheet))));

        String formula = """
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="4">
                <c r="B4" t="str"><f>HYPERLINK("http://example.com")</f><v>shown</v></c><c r="D4" t="inlineStr"><is><r><t>a</t></r><r><t>b</t></r></is></c>
                </row></sheetData><hyperlinks><hyperlink ref="B4"/></hyperlinks></worksheet>""";
        assertEquals(List.of(new ExcelReader.Row(4, List.of("", "shown", "", "ab"))),
                ExcelReader.read(OtpFile.zip(Map.of("xl/worksheets/sheet1.xml", formula))));
    }
}
