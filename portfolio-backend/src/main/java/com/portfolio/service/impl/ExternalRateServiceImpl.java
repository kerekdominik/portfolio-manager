package com.portfolio.service.impl;

import com.portfolio.exception.ExternalApiException;
import com.portfolio.service.ExternalRateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

@Service
public class ExternalRateServiceImpl implements ExternalRateService {

    private static final String ECB_FILES_URL = "https://www.ecb.europa.eu/stats/eurofxref/";

    private final HttpClient client;

    @Autowired
    public ExternalRateServiceImpl() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    ExternalRateServiceImpl(HttpClient client) {
        this.client = client;
    }

    @Override
    public NavigableMap<LocalDate, Map<String, BigDecimal>> recentRates() throws IOException, InterruptedException {
        return download("eurofxref-hist-90d.xml");
    }

    @Override
    public NavigableMap<LocalDate, Map<String, BigDecimal>> allRates() throws IOException, InterruptedException {
        return download("eurofxref-hist.xml");
    }

    private NavigableMap<LocalDate, Map<String, BigDecimal>> download(String file) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ECB_FILES_URL + file))
                .timeout(Duration.ofMinutes(1))
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("ECB request failed with HTTP status " + response.statusCode());
        }
        NavigableMap<LocalDate, Map<String, BigDecimal>> rates;
        try {
            rates = parse(response.body());
        } catch (XMLStreamException | RuntimeException e) {
            throw new ExternalApiException("The ECB rates could not be read", e);
        }
        if (rates.isEmpty()) {
            throw new ExternalApiException("The ECB answer has no rates");
        }
        return rates;
    }

    // <Cube time="2026-12-29"><Cube currency="USD" rate="1.0662"/>...</Cube>
    private static NavigableMap<LocalDate, Map<String, BigDecimal>> parse(String xml) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        // the file has no document type, and one could make the parser read other files
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

        NavigableMap<LocalDate, Map<String, BigDecimal>> rates = new TreeMap<>();
        Map<String, BigDecimal> ofDay = Map.of();
        XMLStreamReader reader = factory.createXMLStreamReader(new StringReader(xml));
        while (reader.hasNext()) {
            if (reader.next() != XMLStreamConstants.START_ELEMENT) {
                continue;
            }
            String day = reader.getAttributeValue(null, "time");
            String currency = reader.getAttributeValue(null, "currency");
            if (day != null) {
                ofDay = new HashMap<>();
                rates.put(LocalDate.parse(day), ofDay);
            } else if (currency != null) {
                ofDay.put(currency, new BigDecimal(reader.getAttributeValue(null, "rate")));
            }
        }
        return rates;
    }
}
