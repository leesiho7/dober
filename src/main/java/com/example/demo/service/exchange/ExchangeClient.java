package com.example.demo.service.exchange;

import com.example.demo.model.enums.ExchangeType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Strategy interface for exchange-specific read-only balance retrieval.
 * New exchanges (e.g. Bitget, Gate.io, MEXC) can be added as Spring components implementing this interface.
 */
public interface ExchangeClient {

    ExchangeType getExchangeType();

    ExchangeAccountSnapshot fetchAccountSnapshot(ExchangeCredentials credentials);

    /**
     * Rejects keys that can withdraw funds and reports whether the key can also trade
     * (a Read-Only key has {@code canTrade == false}; Read-Write keys are allowed).
     *
     * @throws com.example.demo.service.exception.BusinessRuleException if the withdraw permission is enabled
     * @throws com.example.demo.service.exception.ExchangeApiException  if the permissions cannot be verified
     */
    KeyPermissions verifyKeyPermissions(ExchangeCredentials credentials);

    record KeyPermissions(boolean canTrade) {
    }

    /**
     * Sums executed trade notional (USDT) for fills in [from, to] (both inclusive).
     */
    BigDecimal fetchTradeVolumeUsd(ExchangeCredentials credentials, Instant from, Instant to);

    /**
     * Realized PnL (USDT) of every position close in [from, to] (both inclusive), one entry per close record.
     * Used for win-rate ranking; fees are included as far as the exchange reports them in the close record.
     */
    List<ClosedTrade> fetchClosedPnls(ExchangeCredentials credentials, Instant from, Instant to);

    /** One position-close record: realized PnL and its close time (epoch millis, used to order trades). */
    record ClosedTrade(BigDecimal pnl, long closedAtMillis) {
    }

    /**
     * Live read-only snapshot for the owner's asset view: coin balances (with USD value), open derivative
     * positions and the total account value in USD. Nothing returned here is persisted.
     */
    AssetOverview fetchAssetOverview(ExchangeCredentials credentials);

    record AssetHolding(String symbol, BigDecimal amount, BigDecimal usdValue) {
    }

    /** {@code side} is LONG or SHORT; prices are in quote currency, size in contracts/coins as the exchange reports. */
    record OpenPosition(String symbol, String side, BigDecimal leverage, BigDecimal size, BigDecimal entryPrice,
                        BigDecimal markPrice, BigDecimal liquidationPrice, BigDecimal unrealizedPnl) {
    }

    record AssetOverview(List<AssetHolding> holdings, List<OpenPosition> positions, BigDecimal totalUsd) {
    }

    record ExchangeCredentials(String apiKey, String apiSecret, String apiPassphrase) {
        @Override
        public String toString() {
            return "ExchangeCredentials[***]";
        }
    }

    record ExchangeAccountSnapshot(BigDecimal totalEquityUsdt, Instant fetchedAt) {
    }
}
