package com.example.demo.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Historical point-in-time balance snapshot for an exchange account.
 */
@Entity
@Table(
    name = "balance_snapshots",
    indexes = {
        @Index(name = "idx_snapshot_account_recorded", columnList = "account_id, recorded_at")
    }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BalanceSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private ExchangeAccount account;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal equityUsdt;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal pnlUsdt;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal roiPercent;

    @Column(nullable = false)
    private Instant recordedAt;

    public BalanceSnapshot(ExchangeAccount account, BigDecimal equityUsdt, BigDecimal pnlUsdt, BigDecimal roiPercent, Instant recordedAt) {
        this.account = account;
        this.equityUsdt = equityUsdt;
        this.pnlUsdt = pnlUsdt;
        this.roiPercent = roiPercent;
        this.recordedAt = recordedAt;
    }
}
