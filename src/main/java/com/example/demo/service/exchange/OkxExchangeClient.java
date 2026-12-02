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
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * OKX V5 Account read-only client (/api/v5/account/balance, /api/v5/trade/fills-history).
 */
@Component
public class OkxExchangeClient implements ExchangeClient {

    private static final String BALANCE_PATH = "/api/v5/account/balance";
    private static final String CONFIG_PATH = "/api/v5/account/config";
    private static final String FILLS_PATH = "/api/v5/trade/fills-history";
    private static final String POSITIONS_HISTORY_PATH = "/api/v5/account/positions-history";
    private static final String INSTRUMENTS_PATH = "/api/v5/public/instruments";
    private static final int PAGE_LIMIT = 100;
    private static final List<String> VOLUME_INST_TYPES = List.of("SPOT", "SWAP", "FUTURES");
    private static final DateTimeFormatter OKX_TIMESTAMP_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
        new ParameterizedTypeReference<>() {};

    private final RestClient restClient;
    private final String baseUrl;
    private final CryptoService cryptoService;

    public OkxExchangeClient(RestClient.Builder restClientBuilder, AppProperties appProperties, CryptoService cryptoService) {
        this.baseUrl = appProperties.getExchange().getOkxBaseUrl();
        this.restClient = restClientBuilder
            .baseUrl(baseUrl)
            .build();
        this.cryptoService = cryptoService;
    }

    @Override
    public ExchangeType getExchangeType() {
        return ExchangeType.OKX;
    }

    @Override
    public ExchangeAccountSnapshot fetchAccountSnapshot(ExchangeCredentials credentials) {
        String timestamp = OKX_TIMESTAMP_FORMAT.format(Instant.now());
        String preHash = timestamp + "GET" + BALANCE_PATH;
        String signature = cryptoService.hmacSha256Base64(credentials.apiSecret(), preHash);

        try {
            Map<String, Object> body = restClient.get()
                .uri(BALANCE_PATH)
                .header("OK-ACCESS-KEY", credentials.apiKey())
                .header("OK-ACCESS-SIGN", signature)
                .header("OK-ACCESS-TIMESTAMP", timestamp)
                .header("OK-ACCESS-PASSPHRASE", credentials.apiPassphrase() == null ? "" : credentials.apiPassphrase())
                .retrieve()
                .body(MAP_TYPE);

            if (body == null) {
                throw new ExchangeApiException("Empty response from OKX");
            }
            Object code = body.get("code");
            if (code == null || !"0".equals(code.toString())) {
                throw new ExchangeApiException("OKX API error: " + body.get("msg"));
            }

            List<Map<String, Object>> data = ExchangeResponseSupport.asMapList(body.get("data"), "OKX data");
            if (data.isEmpty()) {
                return new ExchangeAccountSnapshot(BigDecimal.ZERO, Instant.now());
            }

            BigDecimal totalEq = ExchangeResponseSupport.parseDecimal(data.get(0).get("totalEq"), "totalEq");
            return new ExchangeAccountSnapshot(totalEq, Instant.now());
        } catch (RestClientException ex) {
            throw new ExchangeApiException("OKX API request failed: " + ex.getMessage(), ex);
        }
    }

    /** Trading-account coin balances (eqUsd) plus open positions from /account/positions. */
    @Override
    public AssetOverview fetchAssetOverview(ExchangeCredentials credentials) {
        List<Map<String, Object>> balances = signedGet(BALANCE_PATH, "", credentials);
        List<AssetHolding> holdings = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        if (!balances.isEmpty()) {
            Map<String, Object> account = balances.get(0);
            total = ExchangeResponseSupport.parseDecimal(account.get("totalEq"), "totalEq");
            if (account.get("details") != null) {
                for (Map<String, Object> detail : ExchangeResponseSupport.asMapList(account.get("details"), "OKX details")) {
                    Object cash = detail.get("cashBal") != null ? detail.get("cashBal") : detail.get("eq");
                    BigDecimal amount = ExchangeResponseSupport.parseDecimal(cash, "cashBal");
                    if (amount.signum() > 0) {
                        holdings.add(new AssetHolding(String.valueOf(detail.get("ccy")), amount,
                            ExchangeResponseSupport.parseDecimal(detail.get("eqUsd"), "eqUsd")));
                    }
                }
            }
        }

        List<OpenPosition> positions = new ArrayList<>();
        for (Map<String, Object> row : signedGet("/api/v5/account/positions", "", credentials)) {
            BigDecimal pos = ExchangeResponseSupport.parseDecimal(row.get("pos"), "pos");
            if (pos.signum() == 0) {
                continue;
            }
            String posSide = String.valueOf(row.get("posSide")).toLowerCase(Locale.ROOT);
            // net mode reports the direction through the sign of pos
            boolean isShort = "short".equals(posSide) || ("net".equals(posSide) && pos.signum() < 0);
            positions.add(new OpenPosition(
                String.valueOf(row.get("instId")),
                isShort ? "SHORT" : "LONG",
                ExchangeResponseSupport.parseDecimal(row.get("lever"), "lever"),
                pos.abs(),
                ExchangeResponseSupport.parseDecimal(row.get("avgPx"), "avgPx"),
                ExchangeResponseSupport.parseDecimal(row.get("markPx"), "markPx"),
                ExchangeResponseSupport.parseDecimal(row.get("liqPx"), "liqPx"),
                ExchangeResponseSupport.parseDecimal(row.get("upl"), "upl")));
        }
        return ExchangeResponseSupport.overview(holdings, positions, total);
    }

    @Override
    public KeyPermissions verifyKeyPermissions(ExchangeCredentials credentials) {
        List<Map<String, Object>> data = signedGet(CONFIG_PATH, "", credentials);
        if (data.isEmpty() || data.get(0).get("perm") == null) {
            throw new ExchangeApiException("Unable to verify OKX API key permissions");
        }
        // perm is a comma separated list such as "read_only", "read_only,trade" or "read_only,trade,withdraw".
        String perm = data.get(0).get("perm").toString().toLowerCase(Locale.ROOT);
        if (perm.contains("withdraw")) {
            throw new BusinessRuleException("Withdraw permission must be disabled on the API key");
        }
        // Trade permission is allowed (future copy-trading) and only recorded.
        return new KeyPermissions(perm.contains("trade"));
    }

    @Override
    public BigDecimal fetchTradeVolumeUsd(ExchangeCredentials credentials, Instant from, Instant to) {
        BigDecimal total = BigDecimal.ZERO;
        for (String instType : VOLUME_INST_TYPES) {
            total = total.add(sumFills(credentials, instType, from, to));
        }
        return total;
    }

    /**
     * Closed derivative positions via /account/positions-history (newest first, paged by uTime with {@code after}).
     * OKX keeps roughly three months of position history.
     */
    @Override
    public List<ClosedTrade> fetchClosedPnls(ExchangeCredentials credentials, Instant from, Instant to) {
        List<ClosedTrade> pnls = new ArrayList<>();
        for (String instType : List.of("SWAP", "FUTURES")) {
            String after = null;
            boolean reachedStart = false;
            boolean lastPage = false;
            for (int page = 0; page < ExchangeResponseSupport.MAX_PAGES && !reachedStart && !lastPage; page++) {
                String query = "instType=" + instType + "&limit=" + PAGE_LIMIT + (after == null ? "" : "&after=" + after);
                List<Map<String, Object>> rows = signedGet(POSITIONS_HISTORY_PATH, query, credentials);
                ExchangeResponseSupport.pause();
                if (rows.isEmpty()) {
                    lastPage = true;
                    continue;
                }
                for (Map<String, Object> row : rows) {
                    long updatedAt = Long.parseLong(String.valueOf(row.get("uTime")));
                    if (updatedAt < from.toEpochMilli()) {
                        reachedStart = true;
                        break;
                    }
                    if (updatedAt <= to.toEpochMilli()) {
                        pnls.add(new ClosedTrade(
                            ExchangeResponseSupport.parseDecimal(row.get("realizedPnl"), "realizedPnl"), updatedAt));
                    }
                }
                if (rows.size() < PAGE_LIMIT) {
                    lastPage = true;
                    continue;
                }
                after = String.valueOf(rows.get(rows.size() - 1).get("uTime"));
            }
            if (!reachedStart && !lastPage) {
                throw new ExchangeApiException("Too many OKX position history pages for " + instType);
            }
        }
        return pnls;
    }

    private BigDecimal sumFills(ExchangeCredentials credentials, String instType, Instant from, Instant to) {
        BigDecimal total = BigDecimal.ZERO;
        Map<String, Map<String, Object>> instruments = null;
        String after = null;
        for (int page = 0; page < ExchangeResponseSupport.MAX_PAGES; page++) {
            String query = "instType=" + instType + "&begin=" + from.toEpochMilli() + "&end=" + to.toEpochMilli()
                + "&limit=" + PAGE_LIMIT + (after == null ? "" : "&after=" + after);
            List<Map<String, Object>> fills = signedGet(FILLS_PATH, query, credentials);
            ExchangeResponseSupport.pause();
            if (fills.isEmpty()) {
                return total;
            }

            if (!"SPOT".equals(instType) && instruments == null) {
                instruments = loadInstruments(instType);
            }
            for (Map<String, Object> fill : fills) {
                total = total.add(fillNotionalUsd(fill, instruments));
            }
            if (fills.size() < PAGE_LIMIT) {
                return total;
            }
            // Fills come newest first; billId of the last row is the cursor for older records.
            after = String.valueOf(fills.get(fills.size() - 1).get("billId"));
        }
        throw new ExchangeApiException("Too many OKX fill pages for " + instType);
    }

    /**
     * Spot: fillPx * fillSz. Derivatives: fillSz is a contract count, so it is multiplied by the contract value;
     * USD-denominated (inverse) contracts are already in USD, coin-denominated ones also need fillPx.
     */
    private BigDecimal fillNotionalUsd(Map<String, Object> fill, Map<String, Map<String, Object>> instruments) {
        BigDecimal px = ExchangeResponseSupport.parseDecimal(fill.get("fillPx"), "fillPx");
        BigDecimal sz = ExchangeResponseSupport.parseDecimal(fill.get("fillSz"), "fillSz");
        if (instruments == null) {
            return px.multiply(sz);
        }
        Map<String, Object> instrument = instruments.get(String.valueOf(fill.get("instId")));
        if (instrument == null) {
            return px.multiply(sz);
        }
        BigDecimal ctVal = ExchangeResponseSupport.parseDecimal(instrument.get("ctVal"), "ctVal");
        BigDecimal ctMult = ExchangeResponseSupport.parseDecimal(instrument.get("ctMult"), "ctMult");
        BigDecimal contractUnits = sz.multiply(ctVal).multiply(ctMult.signum() == 0 ? BigDecimal.ONE : ctMult);
        boolean usdDenominated = "USD".equalsIgnoreCase(String.valueOf(instrument.get("ctValCcy")));
        return usdDenominated ? contractUnits : contractUnits.multiply(px);
    }

    private Map<String, Map<String, Object>> loadInstruments(String instType) {
        try {
            Map<String, Object> body = restClient.get()
                .uri(URI.create(baseUrl + INSTRUMENTS_PATH + "?instType=" + instType))
                .retrieve()
                .body(MAP_TYPE);
            if (body == null || !"0".equals(String.valueOf(body.get("code")))) {
                throw new ExchangeApiException("OKX instruments error: " + (body == null ? "empty" : body.get("msg")));
            }
            Map<String, Map<String, Object>> byId = new HashMap<>();
            for (Map<String, Object> instrument : ExchangeResponseSupport.asMapList(body.get("data"), "OKX instruments")) {
                byId.put(String.valueOf(instrument.get("instId")), instrument);
            }
            return byId;
        } catch (RestClientException ex) {
            throw new ExchangeApiException("OKX API request failed: " + ex.getMessage(), ex);
        }
    }

    /** Signed GET returning the {@code data} array. The query string is part of the signed pre-hash. */
    private List<Map<String, Object>> signedGet(String path, String query, ExchangeCredentials credentials) {
        String timestamp = OKX_TIMESTAMP_FORMAT.format(Instant.now());
        String requestPath = query.isEmpty() ? path : path + "?" + query;
        String signature = cryptoService.hmacSha256Base64(credentials.apiSecret(), timestamp + "GET" + requestPath);
        try {
            Map<String, Object> body = restClient.get()
                .uri(URI.create(baseUrl + requestPath))
                .header("OK-ACCESS-KEY", credentials.apiKey())
                .header("OK-ACCESS-SIGN", signature)
                .header("OK-ACCESS-TIMESTAMP", timestamp)
                .header("OK-ACCESS-PASSPHRASE", credentials.apiPassphrase() == null ? "" : credentials.apiPassphrase())
                .retrieve()
                .body(MAP_TYPE);
            if (body == null) {
                throw new ExchangeApiException("Empty response from OKX");
            }
            Object code = body.get("code");
            if (code == null || !"0".equals(code.toString())) {
                throw new ExchangeApiException("OKX API error: " + body.get("msg"));
            }
            return ExchangeResponseSupport.asMapList(body.get("data"), "OKX data");
        } catch (RestClientException ex) {
            throw new ExchangeApiException("OKX API request failed: " + ex.getMessage(), ex);
        }
    }
}
