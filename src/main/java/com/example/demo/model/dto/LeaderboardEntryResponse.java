package com.example.demo.model.dto;

import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.enums.AccountStatus;
import com.example.demo.model.enums.ExchangeType;

import java.math.BigDecimal;
import java.time.Instant;

public record LeaderboardEntryResponse(
    int rank,
    Long accountId,
    String traderHandle,
    String displayName,
    ExchangeType exchange,
    BigDecimal initialSeedUsdt,
    BigDecimal currentEquityUsdt,
    BigDecimal pnlUsdt,
    BigDecimal roiPercent,
    BigDecimal totalVolumeUsd,
    BigDecimal winRatePercent,
    int winCount,
    int tradeCount,
    BigDecimal minTakeProfitUsd,
    boolean qualified,
    AccountStatus status,
    Instant lastSyncedAt
) {
    public static LeaderboardEntryResponse from(int rank, ExchangeAccount account, boolean qualified) {
        return new LeaderboardEntryResponse(
            rank,
            account.getId(),
            account.getTrader().getHandle(),
            account.getTrader().getDisplayName(),
            account.getExchange(),
            account.getInitialSeedUsdt(),
            account.getCurrentEquityUsdt(),
            account.getPnlUsdt(),
            account.getRoiPercent(),
            account.getTotalVolumeUsd(),
            account.getWinRatePercent(),
            account.getWinCount(),
            account.getTradeCount(),
            account.getMinTakeProfitUsd(),
            qualified,
            account.getStatus(),
            account.getLastSyncedAt()
        );
    }
}
