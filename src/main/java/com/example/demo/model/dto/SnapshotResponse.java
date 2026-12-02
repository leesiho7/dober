package com.example.demo.model.dto;

import com.example.demo.model.entity.BalanceSnapshot;

import java.math.BigDecimal;
import java.time.Instant;

public record SnapshotResponse(
    Long id,
    BigDecimal equityUsdt,
    BigDecimal pnlUsdt,
    BigDecimal roiPercent,
    Instant recordedAt
) {
    public static SnapshotResponse from(BalanceSnapshot snapshot) {
        return new SnapshotResponse(
            snapshot.getId(),
            snapshot.getEquityUsdt(),
            snapshot.getPnlUsdt(),
            snapshot.getRoiPercent(),
            snapshot.getRecordedAt()
        );
    }
}
