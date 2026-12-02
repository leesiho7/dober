package com.example.demo.service;

import com.example.demo.model.dto.ChallengeBoardResponse;
import com.example.demo.model.dto.ChallengeBoardResponse.CompletedCell;
import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.entity.MinTakeProfitPolicy;
import com.example.demo.model.entity.QuestTable;
import com.example.demo.model.entity.Trader;
import com.example.demo.repository.ExchangeAccountRepository;
import com.example.demo.repository.TraderRepository;
import com.example.demo.service.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the 391-cell 1불 챌린지 board. Each cell is a profit target from {@link QuestTable}, raised to the
 * account's starting-seed tier ($1 / $2 / $3 minimum), and cells are cleared in order by single closed trades
 * whose realized PnL reaches the next target. Progress is kept on the account ({@code questCellsDone}).
 */
@Service
@RequiredArgsConstructor
public class ChallengeBoardService {

    public static final int TOTAL_CELLS = QuestTable.TOTAL_CELLS;

    private final TraderRepository traderRepository;
    private final ExchangeAccountRepository exchangeAccountRepository;
    private final SeasonService seasonService;

    @Transactional(readOnly = true)
    public ChallengeBoardResponse getBoard(String userId) {
        String handle = userId.trim().toLowerCase(Locale.ROOT);
        Trader trader = traderRepository.findByHandle(handle)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + handle));
        ExchangeAccount account = exchangeAccountRepository
            .findByTraderHandleAndSeasonId(handle, seasonService.getActiveSeasonEntity().getId())
            .orElse(null);
        return build(trader, account);
    }

    static ChallengeBoardResponse build(Trader trader, ExchangeAccount account) {
        BigDecimal floor = account == null
            ? MinTakeProfitPolicy.forSeed(BigDecimal.ZERO)
            : MinTakeProfitPolicy.forSeed(account.getInitialSeedUsdt());
        int done = account == null ? 0 : Math.min(account.getQuestCellsDone(), TOTAL_CELLS);

        List<BigDecimal> targets = new ArrayList<>(TOTAL_CELLS);
        List<CompletedCell> completed = new ArrayList<>(done);
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal cleared = BigDecimal.ZERO;
        for (int cell = 1; cell <= TOTAL_CELLS; cell++) {
            BigDecimal target = QuestTable.targetFor(cell, floor);
            targets.add(target);
            total = total.add(target);
            if (cell <= done) {
                cleared = cleared.add(target);
                completed.add(new CompletedCell(cell, "목표 $" + target.toPlainString() + " 달성", target, null));
            }
        }

        double rate = BigDecimal.valueOf(done * 100.0 / TOTAL_CELLS).setScale(2, RoundingMode.HALF_UP).doubleValue();
        return new ChallengeBoardResponse(
            trader.getHandle(),
            trader.getDisplayName(),
            TOTAL_CELLS,
            done,
            rate,
            account == null ? null : floor,
            targets,
            total,
            cleared,
            completed
        );
    }
}
