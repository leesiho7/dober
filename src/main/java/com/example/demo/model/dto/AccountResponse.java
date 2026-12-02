package com.example.demo.model.dto;

import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.enums.AccountStatus;
import com.example.demo.model.enums.ExchangeType;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(
    Long accountId,
    Long seasonId,
    String seasonCode,
    String traderHandle,
    String displayName,
    ExchangeType exchange,
    String maskedApiKey,
    boolean canTrade,
    BigDecimal minTakeProfitUsd,
    int winCount,
    int tradeCount,
    BigDecimal initialSeedUsdt,
    BigDecimal currentEquityUsdt,
    BigDecimal pnlUsdt,
    BigDecimal roiPercent,
    AccountStatus status,
    String statusNote,
    Instant lastSyncedAt
) {
    public static AccountResponse from(ExchangeAccount account) {
        return new AccountResponse(
            account.getId(),
            account.getSeason().getId(),
            account.getSeason().getCode(),
            account.getTrader().getHandle(),
            account.getTrader().getDisplayName(),
            account.getExchange(),
            account.getMaskedApiKey(),
            account.isCanTrade(),
            account.getMinTakeProfitUsd(),
            account.getWinCount(),
            account.getTradeCount(),
            account.getInitialSeedUsdt(),
            account.getCurrentEquityUsdt(),
            account.getPnlUsdt(),
            account.getRoiPercent(),
            account.getStatus(),
            account.getStatusNote(),
            account.getLastSyncedAt()
        );
    }
}
