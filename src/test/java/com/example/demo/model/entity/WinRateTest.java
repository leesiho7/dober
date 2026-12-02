package com.example.demo.model.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WinRateTest {

    @Test
    void minTakeProfitScalesWithStartingEquity() {
        assertEquals(new BigDecimal("1.00"), MinTakeProfitPolicy.forSeed(new BigDecimal("45")));
        assertEquals(new BigDecimal("1.00"), MinTakeProfitPolicy.forSeed(new BigDecimal("70.00")));
        assertEquals(new BigDecimal("2.00"), MinTakeProfitPolicy.forSeed(new BigDecimal("70.01")));
        assertEquals(new BigDecimal("2.00"), MinTakeProfitPolicy.forSeed(new BigDecimal("110")));
        assertEquals(new BigDecimal("2.00"), MinTakeProfitPolicy.forSeed(new BigDecimal("150.00")));
        assertEquals(new BigDecimal("3.00"), MinTakeProfitPolicy.forSeed(new BigDecimal("150.01")));
        assertEquals(new BigDecimal("3.00"), MinTakeProfitPolicy.forSeed(new BigDecimal("225")));
        assertEquals(new BigDecimal("3.00"), MinTakeProfitPolicy.forSeed(new BigDecimal("300")));
    }

    @Test
    void dustProfitsAreExcludedFromWinRate() {
        ExchangeAccount account = new ExchangeAccount(
            new Trader("t", "t"), seasonWithSeed("50"), com.example.demo.model.enums.ExchangeType.BYBIT,
            "k", "s", null, "h", "mask");
        account.startWithEquity(new BigDecimal("50"), java.time.Instant.now()); // min take-profit $1.00

        account.recordClosedPnls(java.util.List.of(
            new BigDecimal("1.00"),   // win
            new BigDecimal("0.40"),   // dust: ignored
            new BigDecimal("-2.00"),  // loss
            new BigDecimal("0"),      // loss (<= 0)
            new BigDecimal("5.00")    // win
        ), java.time.Instant.now());

        assertEquals(4, account.getTradeCount());
        assertEquals(2, account.getWinCount());
        assertEquals(new BigDecimal("50.00"), account.getWinRatePercent());
    }

    @Test
    void minTakeProfitRatchetsUpWithEquityAndNeverDrops() {
        ExchangeAccount account = new ExchangeAccount(
            new Trader("t", "t"), seasonWithSeed("50"), com.example.demo.model.enums.ExchangeType.BYBIT,
            "k", "s", null, "h", "mask");
        account.startWithEquity(new BigDecimal("50"), java.time.Instant.now());
        assertEquals(new BigDecimal("1.00"), account.getMinTakeProfitUsd());

        // Equity grew to $120 during the period: this batch is still judged with $1.00 (1.50 is a win)...
        account.applySnapshot(new BigDecimal("120"), java.time.Instant.now());
        account.recordClosedPnls(java.util.List.of(new BigDecimal("1.50")), java.time.Instant.now());
        assertEquals(1, account.getWinCount());
        // ...and the next trades use $2.00 (1.50 is now dust and ignored, 2.00 wins).
        assertEquals(new BigDecimal("2.00"), account.getMinTakeProfitUsd());
        account.recordClosedPnls(java.util.List.of(new BigDecimal("1.50"), new BigDecimal("2.00")), java.time.Instant.now());
        assertEquals(2, account.getWinCount());
        assertEquals(2, account.getTradeCount());

        // Equity drops back under $70: the bar stays at $2.00.
        account.applySnapshot(new BigDecimal("60"), java.time.Instant.now());
        account.recordClosedPnls(java.util.List.of(new BigDecimal("-1")), java.time.Instant.now());
        assertEquals(new BigDecimal("2.00"), account.getMinTakeProfitUsd());

        // Passing $150 raises it to $3.00.
        account.applySnapshot(new BigDecimal("151"), java.time.Instant.now());
        account.recordClosedPnls(java.util.List.of(), java.time.Instant.now());
        assertEquals(new BigDecimal("3.00"), account.getMinTakeProfitUsd());
    }
    private static Season seasonWithSeed(String seed) {
        return new Season("S", "S", new BigDecimal(seed),
            java.time.Instant.now().minusSeconds(3600), java.time.Instant.now().plusSeconds(3600), true);
    }
}
