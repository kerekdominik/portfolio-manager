package com.portfolio.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.entity.asset.external.StockListItem;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.RateLimitException;
import com.portfolio.repository.StockListItemRepository;
import com.portfolio.service.ExternalStockService;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
public class ExternalStockServiceImpl implements ExternalStockService {

    private static final String ALPHA_VANTAGE_QUERY_URL = "https://www.alphavantage.co/query";

    private final StockListItemRepository stockListItemRepository;
    private final HttpClient client;
    private final String apiKey;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public ExternalStockServiceImpl(StockListItemRepository stockListItemRepository,
                                    @Value("${alphavantage.api.key:}") String apiKey) {
        this(stockListItemRepository, HttpClient.newHttpClient(), apiKey);
    }

    ExternalStockServiceImpl(StockListItemRepository stockListItemRepository, HttpClient client, String apiKey) {
        this.stockListItemRepository = stockListItemRepository;
        this.client = client;
        this.apiKey = apiKey;
    }

    @PostConstruct
    @Override
    public List<StockListItem> fetchAllStocks() throws IOException, InterruptedException {
        if (!hasApiKey()) {
            log.warn("ALPHAVANTAGE_API_KEY is not set, skipping the stock list import");
            return List.of();
        }

        // CSV columns: symbol, name, exchange, assetType, ipoDate, delistingDate, status
        List<List<String>> rows = parseCsv(get(queryUrl("LISTING_STATUS", null)));

        List<StockListItem> stockList = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) { // index 0 is the header row
            List<String> data = rows.get(i);
            if (data.size() >= 7) {
                stockList.add(new StockListItem(data.get(0), data.get(1), data.get(2), data.get(3), data.get(6)));
            }
        }

        return stockListItemRepository.saveAll(stockList);
    }

    // RFC 4180: fields may be quoted, and a quoted field may contain commas, line breaks, or doubled quotes.
    private static List<List<String>> parseCsv(String csv) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;

        for (int i = 0; i < csv.length(); i++) {
            char c = csv.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == 13 || c == 10) {
                if (c == 13 && i + 1 < csv.length() && csv.charAt(i + 1) == 10) {
                    i++;
                }
                row.add(field.toString());
                field.setLength(0);
                if (!(row.size() == 1 && row.get(0).isEmpty())) {
                    rows.add(row);
                }
                row = new ArrayList<>();
            } else {
                field.append(c);
            }
        }

        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }

    @Override
    public Double getCurrentStockPriceInUSD(String symbol) throws IOException, InterruptedException {
        if (!hasApiKey()) {
            throw new ExternalApiException("Alpha Vantage API key is not configured (set ALPHAVANTAGE_API_KEY)");
        }

        JsonNode price = query("GLOBAL_QUOTE", symbol).path("Global Quote").path("05. price");

        if (price.isMissingNode()) {
            throw new ExternalApiException("No data found for symbol: " + symbol);
        }

        return Double.parseDouble(price.asText());
    }

    @Override
    public boolean isConfigured() {
        return hasApiKey();
    }

    @Override
    public Optional<Double> getYearEndClose(String symbol, int year) throws IOException, InterruptedException {
        JsonNode months = query("TIME_SERIES_MONTHLY", symbol).path("Monthly Time Series");

        if (months.isMissingNode()) {
            throw new ExternalApiException("No monthly prices found for symbol: " + symbol);
        }

        // keys are the last trading day of each month
        String december = year + "-12-";
        return months.properties().stream()
                .filter(month -> month.getKey().startsWith(december))
                .map(month -> Double.parseDouble(month.getValue().path("4. close").asText()))
                .findFirst();
    }

    private JsonNode query(String function, String symbol) throws IOException, InterruptedException {
        JsonNode response = objectMapper.readTree(get(queryUrl(function, symbol)));
        // over the limit Alpha Vantage still answers 200, with only a note
        if (response.has("Information") || response.has("Note")) {
            throw new RateLimitException("Alpha Vantage request limit reached");
        }
        return response;
    }

    private boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    private String queryUrl(String function, String symbol) {
        StringBuilder url = new StringBuilder(ALPHA_VANTAGE_QUERY_URL).append("?function=").append(function);
        if (symbol != null) {
            url.append("&symbol=").append(URLEncoder.encode(symbol, StandardCharsets.UTF_8));
        }
        return url.append("&apikey=").append(URLEncoder.encode(apiKey, StandardCharsets.UTF_8)).toString();
    }

    private String get(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            // never log the URL: it contains the API key
            throw new IOException("Alpha Vantage request failed with HTTP status " + response.statusCode());
        }
        return response.body();
    }
}
