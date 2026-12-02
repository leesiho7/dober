package com.example.demo.service;

import com.example.demo.model.dto.ChallengeBoardResponse;
import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.entity.Season;
import com.example.demo.model.entity.Trader;
import com.example.demo.model.enums.ExchangeType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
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

    @Test
    void userWithoutAccountOnlyHasSignupCell() {
        ChallengeBoardResponse board = ChallengeBoardService.build(new Trader("alice", "Alice"), null);

        assertThat(board.totalCells()).isEqualTo(391);
        assertThat(board.completedCount()).isEqualTo(1);
        assertThat(board.completedCells()).extracting(c -> c.cell()).containsExactly(1);
        assertThat(board.minTakeProfitUsd()).isNull();
        assertThat(board.completionRate()).isEqualTo(0.26);
    }

    @Test
    void linkedAccountFillsApiCellAndTradesFillTheRest() {
        ExchangeAccount account = accountWithSeed("50");
        // 2 wins, 1 loss, 1 dust (ignored): 3 counted trades, 2 wins
        account.recordClosedPnls(List.of(
            new BigDecimal("1.50"), new BigDecimal("0.20"), new BigDecimal("-1"), new BigDecimal("2.00")), Instant.now());

        ChallengeBoardResponse board = ChallengeBoardService.build(new Trader("alice", "Alice"), account);

        // signup, api key, first trade, win #1, win #2
        assertThat(board.completedCount()).isEqualTo(5);
        assertThat(board.completedCells().stream().map(c -> c.cell()).collect(Collectors.toList()))
            .containsExactly(1, 2, 3, 4, 5);
        assertThat(board.completedCells().get(3).title()).contains("1회").contains("$1.00");
        assertThat(board.minTakeProfitUsd()).isEqualByComparingTo("1.00");
    }

    @Test
    void boardIsCappedAtTotalCells() {
        ExchangeAccount account = accountWithSeed("50");
        List<BigDecimal> manyWins = IntStream.range(0, 500).mapToObj(i -> new BigDecimal("1.50")).toList();
        account.recordClosedPnls(manyWins, Instant.now());

        ChallengeBoardResponse board = ChallengeBoardService.build(new Trader("alice", "Alice"), account);

        assertThat(board.completedCount()).isEqualTo(391);
        assertThat(board.completionRate()).isEqualTo(100.0);
        assertThat(board.completedCells()).hasSize(391);
    }
}
