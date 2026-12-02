package com.example.demo.service.exchange;

import com.example.demo.config.AppProperties;
import com.example.demo.model.enums.ExchangeType;
import com.example.demo.service.CryptoService;
import com.example.demo.service.exception.BusinessRuleException;
import com.example.demo.service.exception.ExchangeApiException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Bybit V5 Unified Account read-only client (/v5/account/wallet-balance, /v5/execution/list).
 */
@Component
public class BybitExchangeClient implements ExchangeClient {

    private static final String RECV_WINDOW = "5000";
    private static final int PAGE_LIMIT = 100;
    /** Inverse contracts are quoted in coin, not USDT, so they are not part of the USDT volume. */
    private static final List<String> VOLUME_CATEGORIES = List.of("linear", "spot");
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
        new ParameterizedTypeReference<>() {};

    private final RestClient restClient;
    private final String baseUrl;
    private final CryptoService cryptoService;

    public BybitExchangeClient(RestClient.Builder restClientBuilder, AppProperties appProperties, CryptoService cryptoService) {
        this.baseUrl = appProperties.getExchange().getBybitBaseUrl();
        this.restClient = restClientBuilder
            .baseUrl(baseUrl)
            .build();
        this.cryptoService = cryptoService;
    }

    @Override
    public ExchangeType getExchangeType() {
        return ExchangeType.BYBIT;
    }

    @Override
    public ExchangeAccountSnapshot fetchAccountSnapshot(ExchangeCredentials credentials) {
        String timestamp = String.valueOf(Instant.now().toEpochMilli());
        String query = "accountType=UNIFIED";
        String signPayload = timestamp + credentials.apiKey() + RECV_WINDOW + query;
        String signature = cryptoService.hmacSha256Hex(credentials.apiSecret(), signPayload);

        try {
            Map<String, Object> body = restClient.get()
                .uri("/v5/account/wallet-balance?" + query)
                .header("X-BAPI-API-KEY", credentials.apiKey())
                .header("X-BAPI-TIMESTAMP", timestamp)
                .header("X-BAPI-RECV-WINDOW", RECV_WINDOW)
                .header("X-BAPI-SIGN", signature)
                .retrieve()
                .body(MAP_TYPE);

            if (body == null) {
                throw new ExchangeApiException("Empty response from Bybit");
            }
            Object retCode = body.get("retCode");
            if (retCode == null || !"0".equals(retCode.toString())) {
                throw new ExchangeApiException("Bybit API error: " + body.get("retMsg"));
            }

            Map<String, Object> result = ExchangeResponseSupport.asMap(body.get("result"), "Bybit result");
            List<Map<String, Object>> list = ExchangeResponseSupport.asMapList(result.get("list"), "Bybit list");
            if (list.isEmpty()) {
                return new ExchangeAccountSnapshot(BigDecimal.ZERO, Instant.now());
            }

            Map<String, Object> wallet = list.get(0);
            Object equityRaw = wallet.get("totalEquity") != null ? wallet.get("totalEquity") : wallet.get("totalWalletBalance");
            BigDecimal totalEquity = ExchangeResponseSupport.parseDecimal(equityRaw, "totalEquity");
            return new ExchangeAccountSnapshot(totalEquity, Instant.now());
        } catch (RestClientException ex) {
            throw new ExchangeApiException("Bybit API request failed: " + ex.getMessage(), ex);
        }
    }

    /** Unified wallet coins (USD value as reported by Bybit) plus open USDT-linear positions. */
    @Override
    public AssetOverview fetchAssetOverview(ExchangeCredentials credentials) {
        Map<String, Object> wallet = signedGet("/v5/account/wallet-balance", "accountType=UNIFIED", credentials);
        List<Map<String, Object>> accounts = ExchangeResponseSupport.asMapList(wallet.get("list"), "Bybit list");
        List<AssetHolding> holdings = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        if (!accounts.isEmpty()) {
            Map<String, Object> account = accounts.get(0);
            Object equityRaw = account.get("totalEquity") != null ? account.get("totalEquity") : account.get("totalWalletBalance");
            total = ExchangeResponseSupport.parseDecimal(equityRaw, "totalEquity");
            if (account.get("coin") != null) {
                for (Map<String, Object> coin : ExchangeResponseSupport.asMapList(account.get("coin"), "Bybit coin")) {
                    BigDecimal amount = ExchangeResponseSupport.parseDecimal(coin.get("walletBalance"), "walletBalance");
                    if (amount.signum() > 0) {
                        holdings.add(new AssetHolding(String.valueOf(coin.get("coin")), amount,
                            ExchangeResponseSupport.parseDecimal(coin.get("usdValue"), "usdValue")));
                    }
                }
            }
        }

        Map<String, Object> positionResult = signedGet(
            "/v5/position/list", "category=linear&settleCoin=USDT&limit=200", credentials);
        List<OpenPosition> positions = new ArrayList<>();
        for (Map<String, Object> row : ExchangeResponseSupport.asMapList(positionResult.get("list"), "Bybit positions")) {
            BigDecimal size = ExchangeResponseSupport.parseDecimal(row.get("size"), "size");
            if (size.signum() == 0) {
                continue;
            }
            positions.add(new OpenPosition(
                String.valueOf(row.get("symbol")),
                "Sell".equalsIgnoreCase(String.valueOf(row.get("side"))) ? "SHORT" : "LONG",
                ExchangeResponseSupport.parseDecimal(row.get("leverage"), "leverage"),
                size,
                ExchangeResponseSupport.parseDecimal(row.get("avgPrice"), "avgPrice"),
                ExchangeResponseSupport.parseDecimal(row.get("markPrice"), "markPrice"),
                ExchangeResponseSupport.parseDecimal(row.get("liqPrice"), "liqPrice"),
                ExchangeResponseSupport.parseDecimal(row.get("unrealisedPnl"), "unrealisedPnl")));
        }
        return ExchangeResponseSupport.overview(holdings, positions, total);
    }

    @Override
    public KeyPermissions verifyKeyPermissions(ExchangeCredentials credentials) {
        Map<String, Object> result = signedGet("/v5/user/query-api", "", credentials);
        Object permissions = result.get("permissions");
        if (permissions == null) {
            throw new ExchangeApiException("Unable to verify Bybit API key permissions");
        }
        // Withdraw shows up as a granted value (e.g. "Withdraw": ["Withdraw"] or Wallet: [..., "Withdraw"]).
        // Only values count: an empty group named Withdraw means the permission is off.
        boolean withdrawGranted = ExchangeResponseSupport.asMap(permissions, "Bybit permissions").values().stream()
            .filter(List.class::isInstance)
            .flatMap(group -> ((List<?>) group).stream())
            .anyMatch(value -> String.valueOf(value).toLowerCase(Locale.ROOT).contains("withdraw"));
        if (withdrawGranted) {
            throw new BusinessRuleException("Withdraw permission must be disabled on the API key");
        }
        // Read-Write keys are allowed (future copy-trading); readOnly == 1 means the key cannot trade.
        Object readOnly = result.get("readOnly");
        if (readOnly == null) {
            throw new ExchangeApiException("Unable to verify Bybit API key read-only flag");
        }
        return new KeyPermissions(!"1".equals(readOnly.toString().trim()));
    }

    @Override
    public BigDecimal fetchTradeVolumeUsd(ExchangeCredentials credentials, Instant from, Instant to) {
        BigDecimal total = BigDecimal.ZERO;
        for (String category : VOLUME_CATEGORIES) {
            Instant windowStart = from;
            while (!windowStart.isAfter(to)) {
                Instant windowEnd = windowStart.plus(ExchangeResponseSupport.MAX_HISTORY_WINDOW);
                if (windowEnd.isAfter(to)) {
                    windowEnd = to;
                }
                total = total.add(sumExecutions(credentials, category, windowStart, windowEnd));
                windowStart = windowEnd.plusMillis(1);
            }
        }
        return total;
    }

    /** USDT-margined (linear) position closes via /v5/position/closed-pnl, in 7-day windows. */
    @Override
    public List<ClosedTrade> fetchClosedPnls(ExchangeCredentials credentials, Instant from, Instant to) {
        List<ClosedTrade> pnls = new ArrayList<>();
        Instant windowStart = from;
        while (!windowStart.isAfter(to)) {
            Instant windowEnd = windowStart.plus(ExchangeResponseSupport.MAX_HISTORY_WINDOW);
            if (windowEnd.isAfter(to)) {
                windowEnd = to;
            }
            collectClosedPnls(credentials, windowStart, windowEnd, pnls);
            windowStart = windowEnd.plusMillis(1);
        }
        return pnls;
    }

    private void collectClosedPnls(ExchangeCredentials credentials, Instant start, Instant end, List<ClosedTrade> out) {
        String cursor = null;
        for (int page = 0; page < ExchangeResponseSupport.MAX_PAGES; page++) {
            String query = "category=linear&startTime=" + start.toEpochMilli()
                + "&endTime=" + end.toEpochMilli() + "&limit=" + PAGE_LIMIT
                + (cursor == null ? "" : "&cursor=" + cursor);
            Map<String, Object> result = signedGet("/v5/position/closed-pnl", query, credentials);
            ExchangeResponseSupport.pause();
            for (Map<String, Object> row : ExchangeResponseSupport.asMapList(result.get("list"), "Bybit closed pnl")) {
                Object time = row.get("updatedTime") != null ? row.get("updatedTime") : row.get("createdTime");
                out.add(new ClosedTrade(
                    ExchangeResponseSupport.parseDecimal(row.get("closedPnl"), "closedPnl"),
                    time == null ? start.toEpochMilli() : Long.parseLong(time.toString())));
            }
            Object next = result.get("nextPageCursor");
            if (next == null || next.toString().isBlank()) {
                return;
            }
            cursor = next.toString();
        }
        throw new ExchangeApiException("Too many Bybit closed-pnl pages");
    }

    private BigDecimal sumExecutions(ExchangeCredentials credentials, String category, Instant start, Instant end) {
        BigDecimal total = BigDecimal.ZERO;
        String cursor = null;
        for (int page = 0; page < ExchangeResponseSupport.MAX_PAGES; page++) {
            String query = "category=" + category + "&startTime=" + start.toEpochMilli()
                + "&endTime=" + end.toEpochMilli() + "&limit=" + PAGE_LIMIT
                + (cursor == null ? "" : "&cursor=" + cursor);
            Map<String, Object> result = signedGet("/v5/execution/list", query, credentials);
            ExchangeResponseSupport.pause();

            for (Map<String, Object> exec : ExchangeResponseSupport.asMapList(result.get("list"), "Bybit executions")) {
                // Only real fills count; funding settlements etc. also appear in this list.
                if ("Trade".equalsIgnoreCase(String.valueOf(exec.get("execType")))) {
                    total = total.add(ExchangeResponseSupport.parseDecimal(exec.get("execValue"), "execValue"));
                }
            }
            Object next = result.get("nextPageCursor");
            if (next == null || next.toString().isBlank()) {
                return total;
            }
            // Bybit returns the cursor already URL-encoded; it is forwarded and signed as-is.
            cursor = next.toString();
        }
        throw new ExchangeApiException("Too many Bybit execution pages for " + category);
    }

    /** Signed GET returning the unwrapped {@code result} object. */
    private Map<String, Object> signedGet(String path, String query, ExchangeCredentials credentials) {
        String timestamp = String.valueOf(Instant.now().toEpochMilli());
        String signature = cryptoService.hmacSha256Hex(
            credentials.apiSecret(), timestamp + credentials.apiKey() + RECV_WINDOW + query);
        try {
            Map<String, Object> body = restClient.get()
                .uri(URI.create(baseUrl + path + (query.isEmpty() ? "" : "?" + query)))
                .header("X-BAPI-API-KEY", credentials.apiKey())
                .header("X-BAPI-TIMESTAMP", timestamp)
                .header("X-BAPI-RECV-WINDOW", RECV_WINDOW)
                .header("X-BAPI-SIGN", signature)
                .retrieve()
                .body(MAP_TYPE);
            if (body == null) {
                throw new ExchangeApiException("Empty response from Bybit");
            }
            Object retCode = body.get("retCode");
            if (retCode == null || !"0".equals(retCode.toString())) {
                throw new ExchangeApiException("Bybit API error: " + body.get("retMsg"));
            }
            return ExchangeResponseSupport.asMap(body.get("result"), "Bybit result");
        } catch (RestClientException ex) {
            throw new ExchangeApiException("Bybit API request failed: " + ex.getMessage(), ex);
        }
    }
}
