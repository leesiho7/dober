package com.example.demo.service;

import com.example.demo.model.dto.LeaderboardEntryResponse;
import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.enums.AccountStatus;
import com.example.demo.repository.ExchangeAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Maintains Season leaderboard rankings using a Redis Sorted Set with DB fallback.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LeaderboardService {

    private static final Duration RANK_TTL = Duration.ofMinutes(15);
    /** Counted trades needed to be ranked by win rate (prevents a lucky 1/1 from topping the board). */
    static final int MIN_TRADES_FOR_RANKING = 25;

    private final StringRedisTemplate stringRedisTemplate;
    private final ExchangeAccountRepository exchangeAccountRepository;

    public void updateAccountScore(ExchangeAccount account) {
        if (account.getStatus() == AccountStatus.DISQUALIFIED) {
            removeAccountScore(account.getSeason().getId(), account.getId());
            return;
        }
        String key = leaderboardKey(account.getSeason().getId());
        double score = account.getWinRatePercent().doubleValue();
        try {
            var zSet = stringRedisTemplate.opsForZSet();
            if (zSet == null) {
                return;
            }
            zSet.add(key, String.valueOf(account.getId()), score);
            stringRedisTemplate.expire(key, RANK_TTL);
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable while updating leaderboard score for account {}: {}", account.getId(), ex.getMessage());
        }
    }

    public void removeAccountScore(Long seasonId, Long accountId) {
        try {
            var zSet = stringRedisTemplate.opsForZSet();
            if (zSet != null) {
                zSet.remove(leaderboardKey(seasonId), String.valueOf(accountId));
            }
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable while removing account {} from leaderboard: {}", accountId, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<LeaderboardEntryResponse> getLeaderboard(Long seasonId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        List<ExchangeAccount> dbAccounts = exchangeAccountRepository.findLeaderboardBySeasonId(
            seasonId,
            AccountStatus.DISQUALIFIED
        );
        if (dbAccounts.isEmpty()) {
            return List.of();
        }

        // Win rate only. Accounts below the minimum trade count are listed after the qualified ones.
        // Tie-breakers: more counted trades, then ROI, then id for stability.
        List<ExchangeAccount> sorted = dbAccounts.stream()
            .sorted(Comparator
                .comparing((ExchangeAccount a) -> isQualified(a)).reversed()
                .thenComparing(ExchangeAccount::getWinRatePercent, Comparator.reverseOrder())
                .thenComparing(Comparator.comparingInt(ExchangeAccount::getTradeCount).reversed())
                .thenComparing(ExchangeAccount::getRoiPercent, Comparator.reverseOrder())
                .thenComparing(ExchangeAccount::getId))
            .limit(safeLimit)
            .toList();

        List<LeaderboardEntryResponse> entries = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            entries.add(LeaderboardEntryResponse.from(i + 1, sorted.get(i), isQualified(sorted.get(i))));
        }
        return entries;
    }

    private static boolean isQualified(ExchangeAccount account) {
        return account.getTradeCount() >= MIN_TRADES_FOR_RANKING;
    }

    private String leaderboardKey(Long seasonId) {
        return "season:" + seasonId + ":leaderboard";
    }
}
