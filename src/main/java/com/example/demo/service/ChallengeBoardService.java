package com.example.demo.service;

import com.example.demo.model.dto.ChallengeBoardResponse;
import com.example.demo.model.dto.ChallengeBoardResponse.CompletedCell;
import com.example.demo.model.entity.ExchangeAccount;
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
 * Builds the 391-cell quest board straight from stored account counters (no separate progress table, so the
 * board can never drift from the ranking data):
 * <ol>
 *   <li>cell 1: signed up</li>
 *   <li>cell 2: exchange API key linked</li>
 *   <li>cell 3: first counted trade</li>
 *   <li>cells 4..391: the k-th take-profit that reached the account's minimum take-profit</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class ChallengeBoardService {

    public static final int TOTAL_CELLS = 391;
    private static final int ONBOARDING_CELLS = 3;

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
        List<CompletedCell> completed = new ArrayList<>();
        completed.add(new CompletedCell(1, "회원가입 완료", trader.getCreatedAt()));

        if (account != null) {
            completed.add(new CompletedCell(2, "거래소 API 키 연동 완료", account.getCreatedAt()));
            if (account.getTradeCount() >= 1) {
                completed.add(new CompletedCell(3, "첫 거래 청산 집계", null));
            }
            int wins = Math.min(account.getWinCount(), TOTAL_CELLS - ONBOARDING_CELLS);
            String threshold = "$" + account.getMinTakeProfitUsd().setScale(2, RoundingMode.HALF_UP).toPlainString();
            // Wins imply at least one counted trade, so the completed cells stay a contiguous prefix.
            for (int k = 1; k <= wins; k++) {
                completed.add(new CompletedCell(ONBOARDING_CELLS + k, "최소 익절 " + k + "회 달성 (" + threshold + " 이상)", null));
            }
        }

        double rate = BigDecimal.valueOf(completed.size() * 100.0 / TOTAL_CELLS)
            .setScale(2, RoundingMode.HALF_UP).doubleValue();
        return new ChallengeBoardResponse(
            trader.getHandle(),
            trader.getDisplayName(),
            TOTAL_CELLS,
            completed.size(),
            rate,
            account == null ? null : account.getMinTakeProfitUsd(),
            completed
        );
    }
}
