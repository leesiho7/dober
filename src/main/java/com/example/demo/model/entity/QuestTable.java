package com.example.demo.model.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;

/**
 * The 391 profit targets (USD) of the 1불 챌린지 board, in the order the cells must be cleared.
 * Targets are raised per starting-seed tier: a cell is never worth less than the account's minimum
 * take-profit ( / $2 / $3), so bigger seeds cannot clear cells with dust-sized profits.
 */
public final class QuestTable {

    public static final int TOTAL_CELLS = 391;

    private static final List<BigDecimal> BASE_TARGETS = Arrays.stream(new String[] {
        "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1",
        "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1",
        "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1",
        "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1",
        "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1",
        "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1",
        "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1", "1",
        "1", "1", "1", "1.2", "1.2", "1", "1", "1", "1.7", "1.5", "1", "1", "1",
        "1", "1", "1.5", "1.7", "1.8", "2", "2.3", "2", "2.2", "2", "2", "2", "2",
        "2", "2", "2", "2", "2", "2", "2", "2", "2", "2", "2", "2", "2",
        "2", "2", "2", "2.1", "2", "2", "2", "2", "2", "2", "2", "2", "2.1",
        "2.3", "2.1", "2.3", "2.9", "2.3", "2.6", "2.8", "3", "2.8", "3", "3", "3", "3",
        "3", "3.1", "3.1", "3.1", "3", "3.1", "3.4", "3.5", "4", "4", "4", "4", "4",
        "4", "4.2", "4.3", "4.7", "4.8", "5", "5", "5", "5", "5", "5", "5", "5",
        "5", "5", "5.5", "5", "5", "5", "5", "5", "5", "5", "5", "5", "5",
        "5", "5", "5", "5", "5", "5", "5", "5", "5", "5", "5", "5", "5",
        "5", "5", "5", "5", "5", "5", "5.1", "5.2", "5.3", "5.3", "5.6", "5.6", "5.9",
        "6", "6", "6", "6", "6", "6", "6.1", "6.2", "6.3", "6.5", "6.5", "6.7", "6.8",
        "7", "7", "7", "7", "7", "7.3", "7.6", "7.7", "8", "8.1", "8.2", "9", "9",
        "9", "9", "9.3", "9.9", "10", "10", "10", "10", "10", "10", "10", "10", "10",
        "10", "10", "10", "10", "10", "10", "10", "10", "10", "10", "10", "10", "10",
        "10", "10", "10", "10", "10", "10", "10", "10", "10", "10", "10", "10", "10",
        "10", "10", "10", "10", "10", "10.5", "10.5", "12", "12", "12", "12", "12", "13",
        "14", "14", "14", "15", "15", "15", "15", "15.3", "16", "16", "17", "17", "17",
        "17", "18", "19", "19", "20", "20", "20", "20", "20", "20", "20", "20", "20",
        "21", "21", "23", "23", "24", "25", "26", "28", "28", "30", "30", "30", "31",
        "31", "31", "32", "33", "33", "34", "35", "35", "35", "35", "35", "36", "36",
        "38", "40", "40", "41", "41", "41", "41", "42", "43", "45", "45", "46", "50",
        "50", "50", "50", "50", "50", "50", "50", "51", "51", "51", "54", "56", "56",
        "57", "60", "67", "69", "71", "72", "73", "78", "84", "100", "100", "100", "108",
        "110"
    }).map(BigDecimal::new).toList();

    private QuestTable() {
    }

    /** Target of cell {@code cell} (1-based) for an account whose seed tier has the given minimum take-profit. */
    public static BigDecimal targetFor(int cell, BigDecimal tierMinTakeProfit) {
        BigDecimal base = BASE_TARGETS.get(cell - 1);
        return base.max(tierMinTakeProfit).setScale(2, RoundingMode.HALF_UP);
    }

    /** Sum of all cell targets for the tier. */
    public static BigDecimal totalFor(BigDecimal tierMinTakeProfit) {
        BigDecimal sum = BigDecimal.ZERO;
        for (int cell = 1; cell <= TOTAL_CELLS; cell++) {
            sum = sum.add(targetFor(cell, tierMinTakeProfit));
        }
        return sum;
    }
}