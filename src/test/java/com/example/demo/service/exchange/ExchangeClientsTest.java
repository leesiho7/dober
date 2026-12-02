package com.example.demo.service.exchange;

import com.example.demo.config.AppProperties;
import com.example.demo.service.CryptoService;
import com.example.demo.service.exception.BusinessRuleException;
import com.example.demo.service.exchange.ExchangeClient.ExchangeAccountSnapshot;
import com.example.demo.service.exchange.ExchangeClient.ExchangeCredentials;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ExchangeClientsTest {

    private final AppProperties appProperties = new AppProperties();
    private final CryptoService cryptoService = createCryptoService();

    private CryptoService createCryptoService() {
        appProperties.getCrypto().setSecretKey("test-only-aes-secret-key-0123456789abcdef");
        return new CryptoService(appProperties);
    }

    @Test
    void binanceParsesUsdtBalanceAndUnrealizedPnl() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BinanceExchangeClient client = new BinanceExchangeClient(builder, appProperties, cryptoService);

        server.expect(requestTo(containsString("https://fapi.binance.com/fapi/v2/balance?timestamp=")))
            .andExpect(header("X-MBX-APIKEY", "b-key"))
            .andRespond(withSuccess("""
                [
                  {"asset": "BTC", "balance": "0.0000", "crossUnPnl": "0.0000"},
                  {"asset": "USDT", "balance": "50.5000", "crossUnPnl": "2.2500"}
                ]
                """, MediaType.APPLICATION_JSON));

        ExchangeAccountSnapshot snapshot = client.fetchAccountSnapshot(new ExchangeCredentials("b-key", "b-secret", null));
        assertThat(snapshot.totalEquityUsdt()).isEqualByComparingTo("52.7500");
        server.verify();
    }

    @Test
    void bybitParsesUnifiedTotalEquity() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BybitExchangeClient client = new BybitExchangeClient(builder, appProperties, cryptoService);

        server.expect(requestTo("https://api.bybit.com/v5/account/wallet-balance?accountType=UNIFIED"))
            .andExpect(header("X-BAPI-API-KEY", "by-key"))
            .andRespond(withSuccess("""
                {
                  "retCode": 0,
                  "retMsg": "OK",
                  "result": {
                    "list": [
                      {"totalEquity": "64.125"}
                    ]
                  }
                }
                """, MediaType.APPLICATION_JSON));

        ExchangeAccountSnapshot snapshot = client.fetchAccountSnapshot(new ExchangeCredentials("by-key", "by-secret", null));
        assertThat(snapshot.totalEquityUsdt()).isEqualByComparingTo("64.125");
        server.verify();
    }

    @Test
    void okxParsesTotalEqWithPassphraseHeader() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OkxExchangeClient client = new OkxExchangeClient(builder, appProperties, cryptoService);

        server.expect(requestTo("https://www.okx.com/api/v5/account/balance"))
            .andExpect(header("OK-ACCESS-KEY", "okx-key"))
            .andExpect(header("OK-ACCESS-PASSPHRASE", "okx-pass"))
            .andRespond(withSuccess("""
                {
                  "code": "0",
                  "msg": "",
                  "data": [
                    {"totalEq": "71.80"}
                  ]
                }
                """, MediaType.APPLICATION_JSON));

        ExchangeAccountSnapshot snapshot = client.fetchAccountSnapshot(new ExchangeCredentials("okx-key", "okx-secret", "okx-pass"));
        assertThat(snapshot.totalEquityUsdt()).isEqualByComparingTo("71.80");
        server.verify();
    }

    private static final Instant FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-02T00:00:00Z");

    @Test
    void bybitRejectsWithdrawPermissionAndSumsTradeExecutionValue() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BybitExchangeClient client = new BybitExchangeClient(builder, appProperties, cryptoService);
        ExchangeCredentials credentials = new ExchangeCredentials("by-key", "by-secret", null);

        server.expect(requestTo("https://api.bybit.com/v5/user/query-api"))
            .andRespond(withSuccess("""
                {"retCode": 0, "retMsg": "OK", "result": {"permissions": {"Wallet": ["AccountTransfer", "Withdraw"]}}}
                """, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.verifyKeyPermissions(credentials))
            .isInstanceOf(BusinessRuleException.class);
        server.verify();
        server.reset();

        // "Withdraw": ["Withdraw"] form is rejected; an empty Withdraw group (permission off) passes.
        server.expect(requestTo("https://api.bybit.com/v5/user/query-api"))
            .andRespond(withSuccess("""
                {"retCode": 0, "retMsg": "OK", "result": {"permissions": {"Withdraw": ["Withdraw"]}}}
                """, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.verifyKeyPermissions(credentials))
            .isInstanceOf(BusinessRuleException.class);
        server.verify();
        server.reset();
        server.expect(requestTo("https://api.bybit.com/v5/user/query-api"))
            .andRespond(withSuccess("""
                {"retCode": 0, "retMsg": "OK", "result": {"readOnly": 1, "permissions": {"Withdraw": [], "Wallet": ["AccountTransfer"]}}}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.verifyKeyPermissions(credentials).canTrade()).isFalse();
        server.verify();
        server.reset();

        // Read-Write key (readOnly == 0, trade permission) is accepted and flagged canTrade.
        server.expect(requestTo("https://api.bybit.com/v5/user/query-api"))
            .andRespond(withSuccess("""
                {"retCode": 0, "retMsg": "OK", "result": {"readOnly": 0,
                  "permissions": {"ContractTrade": ["Order", "Position"], "Spot": ["SpotTrade"], "Wallet": []}}}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.verifyKeyPermissions(credentials).canTrade()).isTrue();
        server.verify();
        server.reset();

        // Missing readOnly flag cannot be verified -> rejected as an exchange error.
        server.expect(requestTo("https://api.bybit.com/v5/user/query-api"))
            .andRespond(withSuccess("""
                {"retCode": 0, "retMsg": "OK", "result": {"permissions": {"Wallet": []}}}
                """, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.verifyKeyPermissions(credentials))
            .isInstanceOf(com.example.demo.service.exception.ExchangeApiException.class);
        server.verify();
        server.reset();

        server.expect(requestTo(containsString("/v5/execution/list?category=linear")))
            .andRespond(withSuccess("""
                {"retCode": 0, "retMsg": "OK", "result": {"nextPageCursor": "",
                  "list": [{"execType": "Trade", "execValue": "10.5"}, {"execType": "Funding", "execValue": "99"}]}}
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/v5/execution/list?category=spot")))
            .andRespond(withSuccess("""
                {"retCode": 0, "retMsg": "OK", "result": {"nextPageCursor": "",
                  "list": [{"execType": "Trade", "execValue": "4.5"}]}}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.fetchTradeVolumeUsd(credentials, FROM, TO)).isEqualByComparingTo("15.0");
        server.verify();
    }

    @Test
    void closedPnlsAreCollectedPerExchange() {
        ExchangeCredentials credentials = new ExchangeCredentials("key", "secret", "pass");

        RestClient.Builder bybitBuilder = RestClient.builder();
        MockRestServiceServer bybitServer = MockRestServiceServer.bindTo(bybitBuilder).build();
        BybitExchangeClient bybit = new BybitExchangeClient(bybitBuilder, appProperties, cryptoService);
        bybitServer.expect(requestTo(containsString("/v5/position/closed-pnl?category=linear")))
            .andRespond(withSuccess("""
                {"retCode": 0, "retMsg": "OK", "result": {"nextPageCursor": "",
                  "list": [{"closedPnl": "1.25"}, {"closedPnl": "-0.80"}]}}
                """, MediaType.APPLICATION_JSON));
        assertThat(bybit.fetchClosedPnls(credentials, FROM, TO))
            .extracting(trade -> trade.pnl().toPlainString()).containsExactly("1.25", "-0.80");
        bybitServer.verify();

        RestClient.Builder binanceBuilder = RestClient.builder();
        MockRestServiceServer binanceServer = MockRestServiceServer.bindTo(binanceBuilder).build();
        BinanceExchangeClient binance = new BinanceExchangeClient(binanceBuilder, appProperties, cryptoService);
        binanceServer.expect(requestTo(containsString("/fapi/v1/income?")))
            .andExpect(requestTo(containsString("incomeType=REALIZED_PNL")))
            .andRespond(withSuccess("""
                [{"symbol": "BTCUSDT", "income": "2.10"}, {"symbol": "ETHUSDT", "income": "-1.00"}]
                """, MediaType.APPLICATION_JSON));
        assertThat(binance.fetchClosedPnls(credentials, FROM, TO))
            .extracting(trade -> trade.pnl().toPlainString()).containsExactly("2.10", "-1.00");
        binanceServer.verify();

        // OKX: rows newer than the range end are skipped, paging stops at the first row older than the start.
        RestClient.Builder okxBuilder = RestClient.builder();
        MockRestServiceServer okxServer = MockRestServiceServer.bindTo(okxBuilder).build();
        OkxExchangeClient okx = new OkxExchangeClient(okxBuilder, appProperties, cryptoService);
        long inRange = FROM.plusSeconds(3600).toEpochMilli();
        long tooNew = TO.plusSeconds(3600).toEpochMilli();
        long tooOld = FROM.minusSeconds(3600).toEpochMilli();
        okxServer.expect(requestTo(containsString("/api/v5/account/positions-history?instType=SWAP")))
            .andRespond(withSuccess("""
                {"code": "0", "msg": "", "data": [
                  {"uTime": "%d", "realizedPnl": "9.99"},
                  {"uTime": "%d", "realizedPnl": "3.30"},
                  {"uTime": "%d", "realizedPnl": "7.77"}]}
                """.formatted(tooNew, inRange, tooOld), MediaType.APPLICATION_JSON));
        okxServer.expect(requestTo(containsString("/api/v5/account/positions-history?instType=FUTURES")))
            .andRespond(withSuccess("{\"code\": \"0\", \"msg\": \"\", \"data\": []}", MediaType.APPLICATION_JSON));
        assertThat(okx.fetchClosedPnls(credentials, FROM, TO))
            .extracting(trade -> trade.pnl().toPlainString()).containsExactly("3.30");
        okxServer.verify();
    }

    @Test
    void okxRejectsWithdrawPermissionAndConvertsContractFills() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OkxExchangeClient client = new OkxExchangeClient(builder, appProperties, cryptoService);
        ExchangeCredentials credentials = new ExchangeCredentials("okx-key", "okx-secret", "okx-pass");

        server.expect(requestTo("https://www.okx.com/api/v5/account/config"))
            .andRespond(withSuccess("""
                {"code": "0", "msg": "", "data": [{"perm": "read_only,trade,withdraw"}]}
                """, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.verifyKeyPermissions(credentials))
            .isInstanceOf(BusinessRuleException.class);
        server.verify();
        server.reset();

        // trade permission (without withdraw) is accepted and flagged canTrade
        server.expect(requestTo("https://www.okx.com/api/v5/account/config"))
            .andRespond(withSuccess("""
                {"code": "0", "msg": "", "data": [{"perm": "read_only,trade"}]}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.verifyKeyPermissions(credentials).canTrade()).isTrue();
        server.verify();
        server.reset();

        // read_only alone passes with canTrade == false
        server.expect(requestTo("https://www.okx.com/api/v5/account/config"))
            .andRespond(withSuccess("""
                {"code": "0", "msg": "", "data": [{"perm": "read_only"}]}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.verifyKeyPermissions(credentials).canTrade()).isFalse();
        server.verify();
        server.reset();

        // SPOT: 2 * 100 = 200
        server.expect(requestTo(containsString("/api/v5/trade/fills-history?instType=SPOT")))
            .andRespond(withSuccess("""
                {"code": "0", "msg": "", "data": [{"billId": "1", "instId": "BTC-USDT", "fillPx": "100", "fillSz": "2"}]}
                """, MediaType.APPLICATION_JSON));
        // SWAP: 3 contracts * ctVal 0.01 * px 50000 = 1500
        server.expect(requestTo(containsString("/api/v5/trade/fills-history?instType=SWAP")))
            .andRespond(withSuccess("""
                {"code": "0", "msg": "", "data": [{"billId": "2", "instId": "BTC-USDT-SWAP", "fillPx": "50000", "fillSz": "3"}]}
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/api/v5/public/instruments?instType=SWAP")))
            .andRespond(withSuccess("""
                {"code": "0", "msg": "", "data": [{"instId": "BTC-USDT-SWAP", "ctVal": "0.01", "ctMult": "1", "ctValCcy": "BTC"}]}
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/api/v5/trade/fills-history?instType=FUTURES")))
            .andRespond(withSuccess("""
                {"code": "0", "msg": "", "data": []}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.fetchTradeVolumeUsd(credentials, FROM, TO)).isEqualByComparingTo("1700");
        server.verify();
    }

    @Test
    void binanceRejectsWithdrawPermissionAndSumsQuoteQtyPerTradedSymbol() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BinanceExchangeClient client = new BinanceExchangeClient(builder, appProperties, cryptoService);
        ExchangeCredentials credentials = new ExchangeCredentials("b-key", "b-secret", null);

        server.expect(requestTo(containsString("https://api.binance.com/sapi/v1/account/apiRestrictions?")))
            .andRespond(withSuccess("""
                {"enableWithdrawals": true, "enableReading": true}
                """, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.verifyKeyPermissions(credentials))
            .isInstanceOf(BusinessRuleException.class);
        server.verify();
        server.reset();

        // withdraw off + futures on -> accepted, canTrade true; reading only -> canTrade false
        server.expect(requestTo(containsString("https://api.binance.com/sapi/v1/account/apiRestrictions?")))
            .andRespond(withSuccess("""
                {"enableWithdrawals": false, "enableReading": true, "enableFutures": true, "enableSpotAndMarginTrading": false}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.verifyKeyPermissions(credentials).canTrade()).isTrue();
        server.verify();
        server.reset();
        server.expect(requestTo(containsString("https://api.binance.com/sapi/v1/account/apiRestrictions?")))
            .andRespond(withSuccess("""
                {"enableWithdrawals": false, "enableReading": true, "enableFutures": false, "enableSpotAndMarginTrading": false}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.verifyKeyPermissions(credentials).canTrade()).isFalse();
        server.verify();
        server.reset();

        server.expect(requestTo(containsString("https://fapi.binance.com/fapi/v1/income?")))
            .andRespond(withSuccess("""
                [{"symbol": "BTCUSDT"}, {"symbol": "BTCUSDT"}, {"symbol": "ETHUSDT"}]
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/fapi/v1/userTrades?")))
            .andRespond(withSuccess("""
                [{"id": 1, "time": 1764547200000, "quoteQty": "100.5"}, {"id": 2, "time": 1764547300000, "quoteQty": "20"}]
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/fapi/v1/userTrades?")))
            .andRespond(withSuccess("""
                [{"id": 7, "time": 1764547400000, "quoteQty": "9.5"}]
                """, MediaType.APPLICATION_JSON));
        assertThat(client.fetchTradeVolumeUsd(credentials, FROM, TO)).isEqualByComparingTo("130");
        server.verify();
    }
}
