package com.example.demo.model.entity;

import com.example.demo.model.enums.AccountStatus;
import com.example.demo.model.enums.ExchangeType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class ExchangeAccountTest {

    @Test
    void applySnapshotCalculatesPnlAndRoiAgainstFiftyDollarSeed() {
        Season season = new Season(
            "2026-12-S1",
            "2026-12 Season 1",
            new BigDecimal("50.00"),
            Instant.parse("2026-12-01T00:00:00Z"),
            Instant.parse("2026-12-31T23:59:59Z"),
            true
        );
        Trader trader = new Trader("alpha", "Alpha");
        ExchangeAccount account = new ExchangeAccount(
            trader,
            season,
            ExchangeType.BYBIT,
            "encKey",
            "encSecret",
            null,
            "hash",
            "abcd****wxyz"
        );

        account.applySnapshot(new BigDecimal("75.00"), Instant.parse("2026-12-02T00:00:00Z"));
        assertThat(account.getPnlUsdt()).isEqualByComparingTo("25.0000");
        assertThat(account.getRoiPercent()).isEqualByComparingTo("50.0000");
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);

        account.applySnapshot(new BigDecimal("40.00"), Instant.parse("2026-12-03T00:00:00Z"));
        assertThat(account.getPnlUsdt()).isEqualByComparingTo("-10.0000");
        assertThat(account.getRoiPercent()).isEqualByComparingTo("-20.0000");
    }
}
