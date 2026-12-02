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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Binance Futures read-only client (/fapi/v2/balance, /fapi/v1/userTrades).
 * Withdraw permission is read from the spot host (/sapi/v1/account/apiRestrictions).
 */
@Component
public class BinanceExchangeClient implements ExchangeClient {

    private static final int PAGE_LIMIT = 1000;
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST_TYPE =
        new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
        new ParameterizedTypeReference<>() {};

    private final RestClient restClient;
    private final String futuresBaseUrl;
    private final String spotBaseUrl;
    private final CryptoService cryptoService;

    public BinanceExchangeClient(RestClient.Builder restClientBuilder, AppProperties appProperties, CryptoService cryptoService) {
        this.futuresBaseUrl = appProperties.getExchange().getBinanceBaseUrl();
        this.spotBaseUrl = appProperties.getExchange().getBinanceSpotBaseUrl();
        this.restClient = restClientBuilder
            .baseUrl(futuresBaseUrl)
            .build();
        this.cryptoService = cryptoService;
    }

    @Override
    public ExchangeType getExchangeType() {
        return ExchangeType.BINANCE;
    }

    @Override
    public ExchangeAccountSnapshot fetchAccountSnapshot(ExchangeCredentials credentials) {
        long timestamp = Instant.now().toEpochMilli();
        String query = "timestamp=" + timestamp + "&recvWindow=5000";
        String signature = cryptoService.hmacSha256Hex(credentials.apiSecret(), query);

        try {
            List<Map<String, Object>> assets = restClient.get()
                .uri("/fapi/v2/balance?" + query + "&signature=" + signature)
                .header("X-MBX-APIKEY", credentials.apiKey())
                .retrieve()
                .body(LIST_TYPE);

            if (assets == null) {
                throw new ExchangeApiException("Empty response from Binance");
            }

            BigDecimal usdtEquity = assets.stream()
                .filter(entry -> "USDT".equalsIgnoreCase(String.valueOf(entry.get("asset"))))
                .findFirst()
                .map(entry -> ExchangeResponseSupport.parseDecimal(entry.get("balance"), "balance")
                    .add(ExchangeResponseSupport.parseDecimal(entry.get("crossUnPnl"), "crossUnPnl")))
                .orElse(BigDecimal.ZERO);

            return new ExchangeAccountSnapshot(usdtEquity, Instant.now());
        } catch (RestClientException ex) {
            throw new ExchangeApiException("Binance API request failed: " + ex.getMessage(), ex);
        }
    }

    private static final Set<String> USD_STABLE = Set.of("USDT", "USDC", "BUSD", "FDUSD", "USD");

    /**
     * Futures wallet balances and open positions. Non-stable assets are valued with the public USDT
     * ticker (unknown assets count as 0); the total adds the unrealized PnL of the wallet.
     */
    @Override
    public AssetOverview fetchAssetOverview(ExchangeCredentials credentials) {
        List<Map<String, Object>> balances = signedGet(futuresBaseUrl, "/fapi/v2/balance", "", credentials, LIST_TYPE);
        if (balances == null) {
            throw new ExchangeApiException("Empty response from Binance");
        }
        Map<String, BigDecimal> prices = fetchUsdtPrices();
        List<AssetHolding> holdings = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> entry : balances) {
            String asset = String.valueOf(entry.get("asset"));
            BigDecimal amount = ExchangeResponseSupport.parseDecimal(entry.get("balance"), "balance");
            total = total.add(ExchangeResponseSupport.parseDecimal(entry.get("crossUnPnl"), "crossUnPnl"));
            if (amount.signum() <= 0) {
                continue;
            }
            BigDecimal price = USD_STABLE.contains(asset) ? BigDecimal.ONE : prices.getOrDefault(asset, BigDecimal.ZERO);
            BigDecimal usdValue = amount.multiply(price);
            total = total.add(usdValue);
            holdings.add(new AssetHolding(asset, amount, usdValue));
        }

        List<Map<String, Object>> risks = signedGet(futuresBaseUrl, "/fapi/v2/positionRisk", "", credentials, LIST_TYPE);
        List<OpenPosition> positions = new ArrayList<>();
        for (Map<String, Object> row : risks == null ? List.<Map<String, Object>>of() : risks) {
            BigDecimal amount = ExchangeResponseSupport.parseDecimal(row.get("positionAmt"), "positionAmt");
            if (amount.signum() == 0) {
                continue;
            }
            positions.add(new OpenPosition(
                String.valueOf(row.get("symbol")),
                amount.signum() < 0 ? "SHORT" : "LONG",
                ExchangeResponseSupport.parseDecimal(row.get("leverage"), "leverage"),
                amount.abs(),
                ExchangeResponseSupport.parseDecimal(row.get("entryPrice"), "entryPrice"),
                ExchangeResponseSupport.parseDecimal(row.get("markPrice"), "markPrice"),
                ExchangeResponseSupport.parseDecimal(row.get("liquidationPrice"), "liquidationPrice"),
                ExchangeResponseSupport.parseDecimal(row.get("unRealizedProfit"), "unRealizedProfit")));
        }
        return ExchangeResponseSupport.overview(holdings, positions, total);
    }

    /** Public ticker prices keyed by base asset (only *USDT symbols); failures just mean unpriced assets. */
    private Map<String, BigDecimal> fetchUsdtPrices() {
        Map<String, BigDecimal> prices = new java.util.HashMap<>();
        try {
            List<Map<String, Object>> tickers = restClient.get().uri("/fapi/v1/ticker/price").retrieve().body(LIST_TYPE);
            for (Map<String, Object> ticker : tickers == null ? List.<Map<String, Object>>of() : tickers) {
                String symbol = String.valueOf(ticker.get("symbol"));
                if (symbol.endsWith("USDT")) {
                    prices.put(symbol.substring(0, symbol.length() - 4),
                        ExchangeResponseSupport.parseDecimal(ticker.get("price"), "price"));
                }
            }
        } catch (RestClientException ex) {
            // valuation falls back to stablecoins only
        }
        return prices;
    }

    @Override
    public KeyPermissions verifyKeyPermissions(ExchangeCredentials credentials) {
        Map<String, Object> restrictions = signedGet(
            spotBaseUrl, "/sapi/v1/account/apiRestrictions", "", credentials, MAP_TYPE);
        if (restrictions == null) {
            throw new ExchangeApiException("Empty permission response from Binance");
        }
        if (restrictions.get("enableWithdrawals") == null) {
            throw new ExchangeApiException("Unable to verify Binance withdraw permission");
        }
        if (Boolean.parseBoolean(String.valueOf(restrictions.get("enableWithdrawals")))) {
            throw new BusinessRuleException("Withdraw permission must be disabled on the API key");
        }
        // Futures (needed to read the futures balance) or spot/margin trading counts as trade permission.
        boolean canTrade = isEnabled(restrictions.get("enableFutures"))
            || isEnabled(restrictions.get("enableSpotAndMarginTrading"));
        return new KeyPermissions(canTrade);
    }

    private static boolean isEnabled(Object flag) {
        return flag != null && Boolean.parseBoolean(String.valueOf(flag));
    }

    /**
     * userTrades requires a symbol, so traded symbols are discovered from COMMISSION income records first.
     * History endpoints accept at most 7 days per request, so the range is walked in 7-day windows.
     */
    @Override
    public BigDecimal fetchTradeVolumeUsd(ExchangeCredentials credentials, Instant from, Instant to) {
        BigDecimal total = BigDecimal.ZERO;
        Instant windowStart = from;
        while (!windowStart.isAfter(to)) {
            Instant windowEnd = windowStart.plus(ExchangeResponseSupport.MAX_HISTORY_WINDOW);
            if (windowEnd.isAfter(to)) {
                windowEnd = to;
            }
            for (String symbol : tradedSymbols(credentials, windowStart, windowEnd)) {
                total = total.add(sumSymbolQuoteQty(credentials, symbol, windowStart, windowEnd));
            }
            windowStart = windowEnd.plusMillis(1);
        }
        return total;
    }

    /** Futures REALIZED_PNL income rows (one per closing fill), read in 7-day windows. */
    @Override
    public List<ClosedTrade> fetchClosedPnls(ExchangeCredentials credentials, Instant from, Instant to) {
        List<ClosedTrade> pnls = new ArrayList<>();
        Instant windowStart = from;
        while (!windowStart.isAfter(to)) {
            Instant windowEnd = windowStart.plus(ExchangeResponseSupport.MAX_HISTORY_WINDOW);
            if (windowEnd.isAfter(to)) {
                windowEnd = to;
            }
            boolean finished = false;
            for (int page = 1; page <= ExchangeResponseSupport.MAX_PAGES && !finished; page++) {
                String params = "&incomeType=REALIZED_PNL&startTime=" + windowStart.toEpochMilli()
                    + "&endTime=" + windowEnd.toEpochMilli() + "&page=" + page + "&limit=" + PAGE_LIMIT;
                List<Map<String, Object>> income = signedGet(
                    futuresBaseUrl, "/fapi/v1/income", params, credentials, LIST_TYPE);
                ExchangeResponseSupport.pause();
                if (income == null || income.isEmpty()) {
                    finished = true;
                    continue;
                }
                for (Map<String, Object> row : income) {
                    Object time = row.get("time");
                    pnls.add(new ClosedTrade(
                        ExchangeResponseSupport.parseDecimal(row.get("income"), "income"),
                        time == null ? windowStart.toEpochMilli() : Long.parseLong(time.toString())));
                }
                finished = income.size() < PAGE_LIMIT;
                if (!finished && page == ExchangeResponseSupport.MAX_PAGES) {
                    throw new ExchangeApiException("Too many Binance realized-pnl pages");
                }
            }
            windowStart = windowEnd.plusMillis(1);
        }
        return pnls;
    }

    private Set<String> tradedSymbols(ExchangeCredentials credentials, Instant start, Instant end) {
        Set<String> symbols = new LinkedHashSet<>();
        for (int page = 1; page <= ExchangeResponseSupport.MAX_PAGES; page++) {
            String params = "&incomeType=COMMISSION&startTime=" + start.toEpochMilli()
                + "&endTime=" + end.toEpochMilli() + "&page=" + page + "&limit=" + PAGE_LIMIT;
            List<Map<String, Object>> income = signedGet(
                futuresBaseUrl, "/fapi/v1/income", params, credentials, LIST_TYPE);
            ExchangeResponseSupport.pause();
            if (income == null || income.isEmpty()) {
                return symbols;
            }
            for (Map<String, Object> row : income) {
                Object symbol = row.get("symbol");
                if (symbol != null && !symbol.toString().isBlank()) {
                    symbols.add(symbol.toString());
                }
            }
            if (income.size() < PAGE_LIMIT) {
                return symbols;
            }
        }
        throw new ExchangeApiException("Too many Binance income pages while discovering traded symbols");
    }

    private BigDecimal sumSymbolQuoteQty(ExchangeCredentials credentials, String symbol, Instant start, Instant end) {
        BigDecimal total = BigDecimal.ZERO;
        Set<String> seenIds = new HashSet<>();
        long cursor = start.toEpochMilli();
        for (int page = 0; page < ExchangeResponseSupport.MAX_PAGES; page++) {
            String params = "&symbol=" + symbol + "&startTime=" + cursor
                + "&endTime=" + end.toEpochMilli() + "&limit=" + PAGE_LIMIT;
            List<Map<String, Object>> trades = signedGet(
                futuresBaseUrl, "/fapi/v1/userTrades", params, credentials, LIST_TYPE);
            ExchangeResponseSupport.pause();
            if (trades == null || trades.isEmpty()) {
                return total;
            }
            int fresh = 0;
            long lastTime = cursor;
            for (Map<String, Object> trade : trades) {
                String id = String.valueOf(trade.get("id"));
                if (seenIds.add(id)) {
                    fresh++;
                    total = total.add(ExchangeResponseSupport.parseDecimal(trade.get("quoteQty"), "quoteQty"));
                }
                lastTime = Math.max(lastTime, Long.parseLong(String.valueOf(trade.get("time"))));
            }
            if (trades.size() < PAGE_LIMIT || fresh == 0) {
                return total;
            }
            cursor = lastTime;
        }
        throw new ExchangeApiException("Too many Binance trade pages for " + symbol);
    }

    private <T> T signedGet(
        String baseUrl,
        String path,
        String extraParams,
        ExchangeCredentials credentials,
        ParameterizedTypeReference<T> type
    ) {
        String query = "timestamp=" + Instant.now().toEpochMilli() + "&recvWindow=5000" + extraParams;
        String signature = cryptoService.hmacSha256Hex(credentials.apiSecret(), query);
        try {
            return restClient.get()
                .uri(URI.create(baseUrl + path + "?" + query + "&signature=" + signature))
                .header("X-MBX-APIKEY", credentials.apiKey())
                .retrieve()
                .body(type);
        } catch (RestClientException ex) {
            throw new ExchangeApiException("Binance API request failed: " + ex.getMessage(), ex);
        }
    }
}
