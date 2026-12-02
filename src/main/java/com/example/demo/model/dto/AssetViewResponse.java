package com.example.demo.model.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** The owner's live asset view (never persisted, only returned with the owner's view token). */
public record AssetViewResponse(
    String userId,
    String exchange,
    Instant fetchedAt,
    BigDecimal totalUsd,
    List<Holding> holdings,
    List<Position> positions
) {
    /** {@code sharePercent} is the holding's share of the summed holding value (for the donut chart). */
    public record Holding(String symbol, BigDecimal amount, BigDecimal usdValue, BigDecimal sharePercent) {
    }

    public record Position(String symbol, String side, BigDecimal leverage, BigDecimal size, BigDecimal entryPrice,
                           BigDecimal markPrice, BigDecimal liquidationPrice, BigDecimal unrealizedPnl) {
    }
}
