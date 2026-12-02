package com.example.demo.service;

import com.example.demo.config.AppProperties;
import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.enums.AccountStatus;
import com.example.demo.repository.ExchangeAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Periodically polls linked exchange accounts in the active season to refresh ROI and leaderboard rankings.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyncScheduler {

    private final AppProperties appProperties;
    private final ExchangeAccountRepository exchangeAccountRepository;
    private final AccountService accountService;

    @Scheduled(fixedDelayString = "${app.sync.fixed-delay-ms:60000}")
    public void syncActiveSeasonAccounts() {
        if (!appProperties.getSync().isEnabled()) {
            return;
        }
        List<ExchangeAccount> candidates = exchangeAccountRepository
            .findAllActiveSeasonSyncCandidates(AccountStatus.DISQUALIFIED);
        for (ExchangeAccount candidate : candidates) {
            try {
                accountService.syncAccount(candidate.getId());
            } catch (RuntimeException ex) {
                log.warn("Unexpected error syncing account {}: {}", candidate.getId(), ex.getMessage());
            }
        }
    }
}
