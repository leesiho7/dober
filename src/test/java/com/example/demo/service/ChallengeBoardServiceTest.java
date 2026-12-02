package com.example.demo.service;

import com.example.demo.model.dto.ChallengeBoardResponse;
import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.entity.QuestTable;
import com.example.demo.model.entity.Season;
import com.example.demo.model.entity.Trader;
import com.example.demo.model.enums.ExchangeType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ChallengeBoardServiceTest {

    private static ExchangeAccount accountWithSeed(String seed) {
        Season season = new Season("S", "S", new BigDecimal(seed),
            Instant.now().minusSeconds(3600), Instant.now().plusSeconds(3600), true);
        ExchangeAccount account = new ExchangeAccount(
            new Trader("t", "t"), season, ExchangeType.BYBIT, "k", "s", null, "h", "mask");
        account.startWithEquity(new BigDecimal(seed), Instant.now());
        return account;
    }

    private static List<BigDecimal> pnls(String... values) {
        return java.util.Arrays.stream(values).map(BigDecimal::new).toList();
    }

    @Test
    void questTableMatchesTheOriginalChecklist() {
        assertThat(QuestTable.TOTAL_CELLS).isEqualTo(391);
        assertThat(QuestTable.totalFor(new BigDecimal("1.00"))).isEqualByComparingTo("4839.70");
        assertThat(QuestTable.targetFor(1, new BigDecimal("1.00"))).isEqualByComparingTo("1.00");
        assertThat(QuestTable.targetFor(391, new BigDecimal("1.00"))).isEqualByComparingTo("110.00");
    }

    @Test
    void higherSeedTiersRaiseTheCellTargets() {
        BigDecimal low = QuestTable.totalFor(new BigDecimal("1.00"));
        BigDecimal mid = QuestTable.totalFor(new BigDecimal("2.00"));
        BigDecimal high = QuestTable.totalFor(new BigDecimal("3.00"));

        assertThat(mid).isGreaterThan(low);
        assertThat(high).isGreaterThan(mid);
        assertThat(QuestTable.targetFor(1, new BigDecimal("3.00"))).isEqualByComparingTo("3.00");
        // cells already above the floor keep their value
        assertThat(QuestTable.targetFor(391, new BigDecimal("3.00"))).isEqualByComparingTo("110.00");
    }

    @Test
    void userWithoutAccountHasAnEmptyBoardWithLowTierTargets() {
        ChallengeBoardResponse board = ChallengeBoardService.build(new Trader("alice", "Alice"), null);

        assertThat(board.totalCells()).isEqualTo(391);
        assertThat(board.completedCount()).isZero();
        assertThat(board.completedCells()).isEmpty();
        assertThat(board.tierFloorUsd()).isNull();
        assertThat(board.targets()).hasSize(391);
        assertThat(board.totalTargetUsd()).isEqualByComparingTo("4839.70");
    }

    @Test
    void tradesClearCellsInOrderOneTradePerCell() {
        ExchangeAccount account = accountWithSeed("50"); // $1 tier: targets 1, 1, 1, ...
        // 1.50 clears cell 1; 0.20 is dust; -1 is a loss; 5.00 clears cell 2 (a single trade clears one cell only)
        account.recordClosedPnls(pnls("1.50", "0.20", "-1", "5.00"), Instant.now());

        ChallengeBoardResponse board = ChallengeBoardService.build(new Trader("alice", "Alice"), account);

        assertThat(board.completedCount()).isEqualTo(2);
        assertThat(board.completedCells()).extracting(c -> c.cell()).containsExactly(1, 2);
        assertThat(board.tierFloorUsd()).isEqualByComparingTo("1.00");
        assertThat(board.clearedTargetUsd()).isEqualByComparingTo("2.00");
    }

    @Test
    void aTradeBelowTheNextCellTargetDoesNotClearIt() {
        ExchangeAccount account = accountWithSeed("50");
        // 90 cells worth $1, then cell 91 is $1.2 ... use many $1 wins to reach a higher cell
        account.recordClosedPnls(IntStream.range(0, 91).mapToObj(i -> new BigDecimal("1.00")).toList(), Instant.now());
        int before = ChallengeBoardService.build(new Trader("a", "a"), account).completedCount();
        // next target is above 1.00 for this region of the table or equal; a 0.99 trade can never clear it
        account.recordClosedPnls(pnls("0.99"), Instant.now());

        assertThat(ChallengeBoardService.build(new Trader("a", "a"), account).completedCount()).isEqualTo(before);
    }

    @Test
    void seedTierChangesWhichTradesCountForTheBoard() {
        ExchangeAccount small = accountWithSeed("50");   // $1 floor
        ExchangeAccount large = accountWithSeed("200");  // $3 floor
        small.recordClosedPnls(pnls("1.50"), Instant.now());
        large.recordClosedPnls(pnls("1.50"), Instant.now());

        assertThat(ChallengeBoardService.build(new Trader("s", "s"), small).completedCount()).isEqualTo(1);
        assertThat(ChallengeBoardService.build(new Trader("l", "l"), large).completedCount()).isZero();
        assertThat(ChallengeBoardService.build(new Trader("l", "l"), large).tierFloorUsd()).isEqualByComparingTo("3.00");
    }

    @Test
    void boardIsCappedAtTotalCells() {
        ExchangeAccount account = accountWithSeed("50");
        account.recordClosedPnls(IntStream.range(0, 500).mapToObj(i -> new BigDecimal("500")).toList(), Instant.now());

        ChallengeBoardResponse board = ChallengeBoardService.build(new Trader("alice", "Alice"), account);

        assertThat(board.completedCount()).isEqualTo(391);
        assertThat(board.completionRate()).isEqualTo(100.0);
        assertThat(board.completedCells()).hasSize(391);
        assertThat(board.clearedTargetUsd()).isEqualByComparingTo("4839.70");
    }
}
