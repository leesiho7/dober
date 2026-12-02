package com.example.demo.service.exchange;

import com.example.demo.service.exception.ExchangeApiException;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

final class ExchangeResponseSupport {

    /** Longest time span the history endpoints accept per request (Binance/Bybit: 7 days). */
    static final Duration MAX_HISTORY_WINDOW = Duration.ofDays(7).minusMillis(1);
    /** Safety valve against runaway pagination on a single sync. */
    static final int MAX_PAGES = 50;
    /** Small pause between history requests to stay well within exchange rate limits. */
    private static final long REQUEST_PAUSE_MS = 150L;

    private ExchangeResponseSupport() {
    }

    static void pause() {
        try {
            Thread.sleep(REQUEST_PAUSE_MS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ExchangeApiException("Interrupted while syncing exchange history", ex);
        }
    }

    static BigDecimal parseDecimal(Object raw, String fieldName) {
        if (raw == null) {
            return BigDecimal.ZERO;
        }
        String text = raw.toString().trim();
        if (text.isEmpty()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ex) {
            throw new ExchangeApiException("Invalid numeric field '" + fieldName + "': " + text, ex);
        }
    }

    /** Builds the overview with holdings sorted by USD value, largest first. */
    static ExchangeClient.AssetOverview overview(
        List<ExchangeClient.AssetHolding> holdings, List<ExchangeClient.OpenPosition> positions, BigDecimal totalUsd) {
        List<ExchangeClient.AssetHolding> sorted = holdings.stream()
            .sorted((a, b) -> b.usdValue().compareTo(a.usdValue()))
            .toList();
        return new ExchangeClient.AssetOverview(sorted, List.copyOf(positions), totalUsd);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object value, String context) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new ExchangeApiException("Unexpected object shape in " + context);
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> asMapList(Object value, String context) {
        if (value instanceof List<?> list) {
            return list.stream()
                .map(item -> asMap(item, context))
                .toList();
        }
        throw new ExchangeApiException("Unexpected list shape in " + context);
    }
}
