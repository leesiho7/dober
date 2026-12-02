package com.example.demo.service.exchange;

import com.example.demo.config.AppProperties;
import com.example.demo.service.CryptoService;
import com.example.demo.service.exchange.ExchangeClient.AssetOverview;
import com.example.demo.service.exchange.ExchangeClient.ExchangeCredentials;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Parsing of the owner asset view against the response shapes documented for each exchange. */
class AssetOverviewTest {

    private final AppProperties appProperties = new AppProperties();
    private final CryptoService cryptoService = createCryptoService();

    private CryptoService createCryptoService() {
        appProperties.getCrypto().setSecretKey("test-only-aes-secret-key-0123456789abcdef");
        return new CryptoService(appProperties);
    }

    @Test
    void bybitReadsCoinsAndLinearPositions() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BybitExchangeClient client = new BybitExchangeClient(builder, appProperties, cryptoService);

        server.expect(requestTo("https://api.bybit.com/v5/account/wallet-balance?accountType=UNIFIED"))
            .andRespond(withSuccess("""
                {"retCode": 0, "result": {"list": [{"totalEquity": "22.15", "coin": [
                  {"coin": "ETHW", "walletBalance": "0.00001492", "usdValue": "0.00"},
                  {"coin": "USDT", "walletBalance": "25.5284", "usdValue": "25.52"},
                  {"coin": "XRP", "walletBalance": "0", "usdValue": "0"}
                ]}]}}
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/v5/position/list?category=linear&settleCoin=USDT")))
            .andRespond(withSuccess("""
                {"retCode": 0, "result": {"list": [
                  {"symbol": "BTCUSDT", "side": "Buy", "size": "0.005", "avgPrice": "60136.20", "markPrice": "59463.26",
                   "liqPrice": "58560.80", "leverage": "34", "unrealisedPnl": "-3.36"},
                  {"symbol": "ETHUSDT", "side": "", "size": "0", "avgPrice": "0", "markPrice": "0", "liqPrice": "", "leverage": "1", "unrealisedPnl": "0"}
                ]}}
                """, MediaType.APPLICATION_JSON));

        AssetOverview overview = client.fetchAssetOverview(new ExchangeCredentials("k", "s", null));

        assertThat(overview.totalUsd()).isEqualByComparingTo("22.15");
        assertThat(overview.holdings()).extracting(h -> h.symbol()).containsExactly("USDT", "ETHW"); // sorted, zero dropped
        assertThat(overview.positions()).hasSize(1);
        assertThat(overview.positions().get(0).side()).isEqualTo("LONG");
        assertThat(overview.positions().get(0).liquidationPrice()).isEqualByComparingTo("58560.80");
        assertThat(overview.positions().get(0).unrealizedPnl()).isEqualByComparingTo("-3.36");
        server.verify();
    }

    @Test
    void okxReadsBalanceDetailsAndNetPositions() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OkxExchangeClient client = new OkxExchangeClient(builder, appProperties, cryptoService);

        server.expect(requestTo("https://www.okx.com/api/v5/account/balance"))
            .andRespond(withSuccess("""
                {"code": "0", "data": [{"totalEq": "100.5", "details": [
                  {"ccy": "USDT", "cashBal": "80", "eqUsd": "80"},
                  {"ccy": "BTC", "cashBal": "0.0003", "eqUsd": "20.5"}
                ]}]}
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://www.okx.com/api/v5/account/positions"))
            .andRespond(withSuccess("""
                {"code": "0", "data": [
                  {"instId": "ETH-USDT-SWAP", "posSide": "net", "pos": "-2", "avgPx": "3000", "markPx": "2950",
                   "liqPx": "3500", "lever": "5", "upl": "10"}
                ]}
                """, MediaType.APPLICATION_JSON));

        AssetOverview overview = client.fetchAssetOverview(new ExchangeCredentials("k", "s", "p"));

        assertThat(overview.totalUsd()).isEqualByComparingTo("100.5");
        assertThat(overview.holdings()).extracting(h -> h.symbol()).containsExactly("USDT", "BTC");
        assertThat(overview.positions().get(0).side()).isEqualTo("SHORT");
        assertThat(overview.positions().get(0).size()).isEqualByComparingTo("2");
        server.verify();
    }

    @Test
    void binanceValuesAssetsWithTickerAndReadsOpenPositions() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BinanceExchangeClient client = new BinanceExchangeClient(builder, appProperties, cryptoService);

        server.expect(requestTo(containsString("/fapi/v2/balance?timestamp=")))
            .andRespond(withSuccess("""
                [{"asset": "USDT", "balance": "50", "crossUnPnl": "1.5"},
                 {"asset": "BNB", "balance": "0.1", "crossUnPnl": "0"}]
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://fapi.binance.com/fapi/v1/ticker/price"))
            .andRespond(withSuccess("""
                [{"symbol": "BNBUSDT", "price": "600"}, {"symbol": "BTCUSDT", "price": "60000"}]
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/fapi/v2/positionRisk?timestamp=")))
            .andRespond(withSuccess("""
                [{"symbol": "BTCUSDT", "positionAmt": "0.002", "entryPrice": "60000", "markPrice": "60500",
                  "liquidationPrice": "55000", "leverage": "10", "unRealizedProfit": "1.0"},
                 {"symbol": "ETHUSDT", "positionAmt": "0.000", "entryPrice": "0", "markPrice": "0",
                  "liquidationPrice": "0", "leverage": "10", "unRealizedProfit": "0"}]
                """, MediaType.APPLICATION_JSON));

        AssetOverview overview = client.fetchAssetOverview(new ExchangeCredentials("k", "s", null));

        // 50 USDT + 0.1 BNB * 600 = 110, plus 1.5 unrealized
        assertThat(overview.totalUsd()).isEqualByComparingTo("111.5");
        assertThat(overview.holdings()).extracting(h -> h.symbol()).containsExactly("BNB", "USDT");
        assertThat(overview.positions()).hasSize(1);
        assertThat(overview.positions().get(0).side()).isEqualTo("LONG");
    }
}
