package com.example.demo.model.entity;

import com.example.demo.model.enums.AccountStatus;
import com.example.demo.model.enums.ExchangeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Single read-only exchange account linked by a trader for a given season.
 */
@Entity
@Table(
    name = "exchange_accounts",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_account_trader_season", columnNames = {"trader_id", "season_id"}),
        @UniqueConstraint(name = "uk_account_season_key_hash", columnNames = {"season_id", "api_key_hash"})
    }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExchangeAccount {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trader_id", nullable = false)
    private Trader trader;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "season_id", nullable = false)
    private Season season;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExchangeType exchange;

    @Column(nullable = false, length = 512)
    private String encryptedApiKey;

    @Column(nullable = false, length = 512)
    private String encryptedApiSecret;

    @Column(length = 512)
    private String encryptedApiPassphrase;

    @Column(name = "api_key_hash", nullable = false, length = 64)
    private String apiKeyHash;

    @Column(nullable = false, length = 32)
    private String maskedApiKey;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal initialSeedUsdt;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal currentEquityUsdt;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal pnlUsdt;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal roiPercent;

    /** Cumulative traded notional in USDT (ranking volume score input). */
    @Column(nullable = false, precision = 19, scale = 4, columnDefinition = "decimal(19,4) default 0")
    private BigDecimal totalVolumeUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    /** True when the registered key also has trade (Read-Write) permission; false for Read-Only keys. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean canTrade = false;

    /** Minimum realized profit (USDT) for a closed trade to count as a win; derived from the starting equity. */
    @Column(nullable = false, precision = 19, scale = 4, columnDefinition = "decimal(19,4) default 1")
    private BigDecimal minTakeProfitUsd = BigDecimal.ONE.setScale(4, RoundingMode.HALF_UP);

    /** Counted trades (wins + losses; dust profits below the minimum take-profit are excluded). */
    @Column(nullable = false, columnDefinition = "integer default 0")
    private int tradeCount = 0;

    @Column(nullable = false, columnDefinition = "integer default 0")
    private int winCount = 0;

    /** 1불 챌린지 cells cleared so far (cells fill in order; see {@link QuestTable}). */
    @Column(nullable = false, columnDefinition = "integer default 0")
    private int questCellsDone = 0;

    /** Upper bound (inclusive) of the closed-PnL history already counted; null = not synced yet. */
    private Instant tradeSyncedAt;

    /** Upper bound (inclusive) of the trade history already folded into totalVolumeUsd; null = not synced yet. */
    private Instant volumeSyncedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @Column(length = 255)
    private String statusNote;

    private Instant lastSyncedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public ExchangeAccount(
        Trader trader,
        Season season,
        ExchangeType exchange,
        String encryptedApiKey,
        String encryptedApiSecret,
        String encryptedApiPassphrase,
        String apiKeyHash,
        String maskedApiKey
    ) {
        this.trader = trader;
        this.season = season;
        this.exchange = exchange;
        this.encryptedApiKey = encryptedApiKey;
        this.encryptedApiSecret = encryptedApiSecret;
        this.encryptedApiPassphrase = encryptedApiPassphrase;
        this.apiKeyHash = apiKeyHash;
        this.maskedApiKey = maskedApiKey;
        this.initialSeedUsdt = season.getInitialSeedUsdt();
        this.minTakeProfitUsd = MinTakeProfitPolicy.forSeed(season.getInitialSeedUsdt());
        this.currentEquityUsdt = season.getInitialSeedUsdt();
        this.pnlUsdt = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        this.roiPercent = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        this.status = AccountStatus.ACTIVE;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /**
     * Updates equity, PnL, and ROI against the fixed season initial seed ($50).
     */
    public void applySnapshot(BigDecimal equityUsdt, Instant syncedAt) {
        BigDecimal normalizedEquity = equityUsdt.setScale(4, RoundingMode.HALF_UP);
        this.currentEquityUsdt = normalizedEquity;
        this.pnlUsdt = normalizedEquity.subtract(this.initialSeedUsdt).setScale(4, RoundingMode.HALF_UP);
        if (this.initialSeedUsdt.compareTo(BigDecimal.ZERO) > 0) {
            this.roiPercent = this.pnlUsdt
                .multiply(HUNDRED)
                .divide(this.initialSeedUsdt, 4, RoundingMode.HALF_UP);
        } else {
            this.roiPercent = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        this.status = AccountStatus.ACTIVE;
        this.statusNote = null;
        this.lastSyncedAt = syncedAt;
    }

    /**
     * Starts the account from the equity found when the user joined: that equity becomes the seed
     * against which PnL and ROI are measured.
     */
    public void startWithEquity(BigDecimal equityUsdt, Instant syncedAt) {
        BigDecimal normalizedEquity = equityUsdt.setScale(4, RoundingMode.HALF_UP);
        this.initialSeedUsdt = normalizedEquity;
        this.minTakeProfitUsd = MinTakeProfitPolicy.forSeed(normalizedEquity);
        // Trades closed before joining never count toward the win rate.
        this.tradeSyncedAt = syncedAt;
        applySnapshot(normalizedEquity, syncedAt);
    }

    /**
     * Folds closed-trade PnLs into the win statistics and moves the sync cursor forward.
     * pnl >= minimum: win (counted); 0 < pnl < minimum: dust trade, ignored; pnl <= 0: loss (counted).
     * PnLs must be ordered oldest first; the minimum is raised after the batch from the current equity.
     */
    public void recordClosedPnls(java.util.List<BigDecimal> closedPnls, Instant syncedUntil) {
        // The quest floor is fixed by the starting-seed tier (not the ratchet), so each seed has its own board.
        BigDecimal questFloor = MinTakeProfitPolicy.forSeed(initialSeedUsdt);
        for (BigDecimal pnl : closedPnls) {
            // One trade clears at most one cell: the next cell, if the realized profit reaches its target.
            if (questCellsDone < QuestTable.TOTAL_CELLS
                && pnl.compareTo(QuestTable.targetFor(questCellsDone + 1, questFloor)) >= 0) {
                questCellsDone++;
            }
            if (pnl.compareTo(minTakeProfitUsd) >= 0) {
                winCount++;
                tradeCount++;
            } else if (pnl.signum() <= 0) {
                tradeCount++;
            }
        }
        this.tradeSyncedAt = syncedUntil;
        // Next trades use the tier of the latest equity; the minimum only ever moves up (ratchet), so
        // deliberately losing money cannot lower the bar again.
        BigDecimal tierForCurrentEquity = MinTakeProfitPolicy.forSeed(currentEquityUsdt);
        if (tierForCurrentEquity.compareTo(minTakeProfitUsd) > 0) {
            this.minTakeProfitUsd = tierForCurrentEquity;
        }
    }

    /** Win rate in percent (0 when no counted trades). */
    public BigDecimal getWinRatePercent() {
        if (tradeCount == 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(winCount).multiply(HUNDRED)
            .divide(BigDecimal.valueOf(tradeCount), 2, RoundingMode.HALF_UP);
    }

    public void updateCanTrade(boolean canTrade) {
        this.canTrade = canTrade;
    }

    /** Adds newly synced trade volume and moves the incremental-sync cursor forward. */
    public void addVolume(BigDecimal deltaUsd, Instant syncedUntil) {
        BigDecimal delta = deltaUsd == null ? BigDecimal.ZERO : deltaUsd;
        this.totalVolumeUsd = this.totalVolumeUsd.add(delta).setScale(4, RoundingMode.HALF_UP);
        this.volumeSyncedAt = syncedUntil;
    }

    public void markSyncError(String message) {
        this.status = AccountStatus.SYNC_ERROR;
        this.statusNote = message != null && message.length() > 255 ? message.substring(0, 255) : message;
    }
}
