package com.portfolio.service.impl;

import com.portfolio.exception.ExternalApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExternalRateServiceImplTest {

    /** Shortened from the real file. */
    private static final String FILE = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gesmes:Envelope xmlns:gesmes="http://www.gesmes.org/xml/2002-08-01" xmlns="http://www.ecb.int/vocabulary/2002-08-01/eurofxref">
              <gesmes:subject>Reference rates</gesmes:subject>
              <Cube>
                <Cube time="2026-12-29"><Cube currency="USD" rate="1.0662"/><Cube currency="HUF" rate="365.35"/></Cube>
                <Cube time="2026-12-28"><Cube currency="USD" rate="1.0650"/></Cube>
              </Cube>
            </gesmes:Envelope>""";

    @Mock
    private HttpClient client;
    @Mock
    private HttpResponse<String> response;

    private void answer(int status, String body) throws Exception {
        when(response.statusCode()).thenReturn(status);
        lenient().when(response.body()).thenReturn(body);
        when(client.<String>send(any(), any())).thenReturn(response);
    }

    private String requested() throws Exception {
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(), any());
        return request.getValue().uri().toString();
    }

    @Test
    void readsTheRatesOfEachDay() throws Exception {
        answer(200, FILE);

        var rates = new ExternalRateServiceImpl(client).recentRates();

        assertEquals(List.of(LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 29)), List.copyOf(rates.keySet()));
        assertEquals(new BigDecimal("365.35"), rates.get(LocalDate.of(2026, 12, 29)).get("HUF"));
        assertEquals(new BigDecimal("1.0650"), rates.get(LocalDate.of(2026, 12, 28)).get("USD"));
        assertEquals("https://www.ecb.europa.eu/stats/eurofxref/eurofxref-hist-90d.xml", requested());
    }

    @Test
    void takesTheWholeHistoryFromItsOwnFile() throws Exception {
        answer(200, FILE);

        assertEquals(2, new ExternalRateServiceImpl(client).allRates().size());
        assertEquals("https://www.ecb.europa.eu/stats/eurofxref/eurofxref-hist.xml", requested());
    }

    @Test
    void reportsAFailedRequest() throws Exception {
        answer(503, "");

        assertThrows(IOException.class, () -> new ExternalRateServiceImpl(client).recentRates());
    }

    @Test
    void reportsAnAnswerThatIsNotARateFile() throws Exception {
        answer(200, "<html><body>Maintenance</body></html>");
        assertThrows(ExternalApiException.class, () -> new ExternalRateServiceImpl(client).recentRates());

        answer(200, "not xml");
        assertThrows(ExternalApiException.class, () -> new ExternalRateServiceImpl(client).recentRates());
    }

    @Test
    void refusesADocumentTypeSoThatNoOtherFileCanBeReadThroughIt() throws Exception {
        answer(200, """
                <!DOCTYPE x [<!ENTITY secret SYSTEM "file:///etc/hostname">]>
                <Cube><Cube time="2026-12-29"><Cube currency="USD" rate="&secret;"/></Cube></Cube>""");

        assertThrows(ExternalApiException.class, () -> new ExternalRateServiceImpl(client).recentRates());
    }
}
