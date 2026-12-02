package com.example.demo.model.entity;

import java.math.BigDecimal;

/**
 * Minimum take-profit (USDT) a closed trade needs to count as a win, tiered by the account's starting equity
 * so large accounts cannot inflate their win rate with tiny scalps.
 *
 * <ul>
 *   <li>up to $70: $1.00</li>
 *   <li>above $70 up to $150: $2.00</li>
 *   <li>above $150: $3.00</li>
 * </ul>
 */
public final class MinTakeProfitPolicy {

    private static final BigDecimal LOW_END = new BigDecimal("70.00");
    private static final BigDecimal MID_END = new BigDecimal("150.00");

    private static final BigDecimal TIER_LOW = new BigDecimal("1.00");
    private static final BigDecimal TIER_MID = new BigDecimal("2.00");
    private static final BigDecimal TIER_HIGH = new BigDecimal("3.00");

    private MinTakeProfitPolicy() {
    }

    public static BigDecimal forSeed(BigDecimal seedUsdt) {
        if (seedUsdt == null || seedUsdt.compareTo(LOW_END) <= 0) {
            return TIER_LOW;
        }
        return seedUsdt.compareTo(MID_END) <= 0 ? TIER_MID : TIER_HIGH;
    }
}
