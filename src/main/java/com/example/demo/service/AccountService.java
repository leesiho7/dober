package com.example.demo.service;

import com.example.demo.model.dto.AccountResponse;
import com.example.demo.model.dto.RegisterAccountRequest;
import com.example.demo.model.dto.SnapshotResponse;
import com.example.demo.model.entity.BalanceSnapshot;
import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.entity.Season;
import com.example.demo.model.entity.Trader;
import com.example.demo.repository.BalanceSnapshotRepository;
import com.example.demo.repository.ExchangeAccountRepository;
import com.example.demo.repository.TraderRepository;
import com.example.demo.service.exception.BusinessRuleException;
import com.example.demo.service.exception.DuplicateResourceException;
import com.example.demo.service.exception.ExchangeApiException;
import com.example.demo.service.exception.ResourceNotFoundException;
import com.example.demo.model.enums.ExchangeType;
import com.example.demo.service.exchange.ExchangeClient;
import com.example.demo.service.exchange.ExchangeClient.ExchangeAccountSnapshot;
import com.example.demo.service.exchange.ExchangeClient.ExchangeCredentials;
import com.example.demo.service.exchange.ExchangeClient.KeyPermissions;
import com.example.demo.service.exchange.ExchangeClientRegistry;
import com.example.demo.service.exchange.ExchangeCredentialProvider;
import com.example.demo.model.dto.ParticipationRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Enforces Season 1 rules (1 trader = 1 exchange account, fixed $50 seed) and manages API syncs.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountService {

    /** Fills right before "now" may not be visible through exchange APIs yet; they are picked up next run. */
    private static final long VOLUME_SYNC_LAG_SECONDS = 5L;

    /** Accepted total equity range at join time; main and sub accounts are both allowed. */
    private static final BigDecimal MIN_START_EQUITY_USDT = new BigDecimal("45.00");
    private static final BigDecimal MAX_START_EQUITY_USDT = new BigDecimal("300.00");

    private final TraderRepository traderRepository;
    private final ExchangeAccountRepository exchangeAccountRepository;
    private final BalanceSnapshotRepository balanceSnapshotRepository;
    private final SeasonService seasonService;
    private final CryptoService cryptoService;
    private final ExchangeClientRegistry exchangeClientRegistry;
    private final ExchangeCredentialProvider exchangeCredentialProvider;
    private final LeaderboardService leaderboardService;

    @Transactional
    public AccountResponse registerAccount(RegisterAccountRequest request) {
        Season season = request.seasonId() != null
            ? seasonService.getSeasonEntity(request.seasonId())
            : seasonService.getActiveSeasonEntity();

        String normalizedHandle = request.traderHandle().trim().toLowerCase(Locale.ROOT);
        String displayName = (request.displayName() == null || request.displayName().isBlank())
            ? request.traderHandle().trim()
            : request.displayName().trim();

        Trader trader = traderRepository.findByHandle(normalizedHandle)
            .map(existing -> {
                existing.updateDisplayName(displayName);
                return existing;
            })
            .orElseGet(() -> traderRepository.save(new Trader(normalizedHandle, displayName)));

        String trimmedKey = request.apiKey().trim();
        String trimmedSecret = request.apiSecret().trim();
        String trimmedPassphrase = request.apiPassphrase() == null ? null : request.apiPassphrase().trim();

        return linkExchangeAccount(
            trader,
            season,
            request.exchange(),
            trimmedKey,
            trimmedSecret,
            trimmedPassphrase,
            cryptoService.sha256Hex(trimmedKey),
            false
        );
    }

    /**
     * Links the user's own exchange API key. The key is verified with a live balance call and must not
     * allow withdrawals; the equity found at join time becomes the account's initial seed.
     */
    @Transactional
    public AccountResponse participate(ParticipationRequest request) {
        String normalizedUserId = request.userId().trim().toLowerCase(Locale.ROOT);
        Trader trader = traderRepository.findByHandle(normalizedUserId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + normalizedUserId));

        Season season = seasonService.getActiveSeasonEntity();
        if (!season.isActive()) {
            throw new BusinessRuleException("Season is not active: " + season.getCode());
        }

        Optional<ExchangeAccount> existing = exchangeAccountRepository
            .findByTraderHandleAndSeasonId(normalizedUserId, season.getId());
        if (existing.isPresent()) {
            return AccountResponse.from(existing.get());
        }

        String apiKey = request.apiKey().trim();
        String apiSecret = request.apiSecret().trim();
        String apiPassphrase = request.apiPassphrase() == null || request.apiPassphrase().isBlank()
            ? null
            : request.apiPassphrase().trim();

        return linkExchangeAccount(
            trader,
            season,
            request.exchange(),
            apiKey,
            apiSecret,
            apiPassphrase,
            cryptoService.sha256Hex(apiKey),
            true
        );
    }

    private AccountResponse linkExchangeAccount(
        Trader trader,
        Season season,
        ExchangeType exchange,
        String apiKey,
        String apiSecret,
        String apiPassphrase,
        String apiKeyHash,
        boolean useCurrentEquityAsSeed
    ) {
        validatePassphraseRule(exchange, apiPassphrase);

        if (!season.isActive()) {
            throw new BusinessRuleException("Season is not active: " + season.getCode());
        }
        if (exchangeAccountRepository.existsByTraderIdAndSeasonId(trader.getId(), season.getId())) {
            throw new DuplicateResourceException("Only one exchange account per trader is allowed in this season");
        }
        if (exchangeAccountRepository.existsBySeasonIdAndApiKeyHash(season.getId(), apiKeyHash)) {
            throw new DuplicateResourceException("This exchange API key is already registered in the season");
        }

        ExchangeClient client = exchangeClientRegistry.getClient(exchange);
        ExchangeCredentials credentials = new ExchangeCredentials(apiKey, apiSecret, apiPassphrase);
        // One live balance call proves the key is valid; any failure rejects the registration.
        ExchangeAccountSnapshot initialSnapshot = client.fetchAccountSnapshot(credentials);
        // Withdraw-enabled keys are rejected; Read-Write keys are accepted and flagged via canTrade.
        KeyPermissions permissions = client.verifyKeyPermissions(credentials);
        boolean canTrade = permissions != null && permissions.canTrade();
        if (useCurrentEquityAsSeed) {
            assertStartingEquityInRange(initialSnapshot.totalEquityUsdt());
        }

        ExchangeAccount account = new ExchangeAccount(
            trader,
            season,
            exchange,
            cryptoService.encrypt(apiKey),
            cryptoService.encrypt(apiSecret),
            cryptoService.encrypt(apiPassphrase),
            apiKeyHash,
            cryptoService.maskKey(apiKey)
        );
        if (useCurrentEquityAsSeed) {
            account.startWithEquity(initialSnapshot.totalEquityUsdt(), initialSnapshot.fetchedAt());
        } else {
            account.applySnapshot(initialSnapshot.totalEquityUsdt(), initialSnapshot.fetchedAt());
        }

        account.updateCanTrade(canTrade);

        ExchangeAccount saved = exchangeAccountRepository.save(account);
        saveSnapshot(saved);
        leaderboardService.updateAccountScore(saved);
        return AccountResponse.from(saved);
    }

    @Transactional
    public AccountResponse syncAccount(Long accountId) {
        ExchangeAccount account = exchangeAccountRepository.findDetailedById(accountId)
            .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountId));

        ExchangeCredentials credentials = new ExchangeCredentials(
            cryptoService.decrypt(account.getEncryptedApiKey()),
            cryptoService.decrypt(account.getEncryptedApiSecret()),
            cryptoService.decrypt(account.getEncryptedApiPassphrase())
        );

        ExchangeClient client = exchangeClientRegistry.getClient(account.getExchange());
        try {
            ExchangeAccountSnapshot snapshot = client.fetchAccountSnapshot(credentials);
            account.applySnapshot(snapshot.totalEquityUsdt(), snapshot.fetchedAt());
        } catch (ExchangeApiException ex) {
            account.markSyncError(ex.getMessage());
            return AccountResponse.from(account);
        }

        // Volume is best effort: a failure keeps the cursor, so the same range is retried next run.
        syncVolume(account, client, credentials);
        syncClosedTrades(account, client, credentials);

        saveSnapshot(account);
        leaderboardService.updateAccountScore(account);
        return AccountResponse.from(account);
    }

    /**
     * Folds only the fills since the previous sync into totalVolumeUsd (first run starts at the season start),
     * so the full history is never re-read.
     */
    private void syncVolume(ExchangeAccount account, ExchangeClient client, ExchangeCredentials credentials) {
        Season season = account.getSeason();
        Instant to = Instant.now().minusSeconds(VOLUME_SYNC_LAG_SECONDS);
        if (season.getEndsAt() != null && to.isAfter(season.getEndsAt())) {
            to = season.getEndsAt();
        }
        Instant from = account.getVolumeSyncedAt() == null
            ? season.getStartsAt()
            : account.getVolumeSyncedAt().plusMillis(1);
        if (!from.isBefore(to)) {
            return;
        }
        try {
            BigDecimal delta = client.fetchTradeVolumeUsd(credentials, from, to);
            account.addVolume(delta, to);
        } catch (ExchangeApiException ex) {
            log.warn("Volume sync failed for account {}: {}", account.getId(), ex.getMessage());
        }
    }

    /**
     * Folds closed-trade PnLs since the previous sync into the win statistics (win rate ranking). Best effort:
     * a failure keeps the cursor so the same range is retried next run.
     */
    private void syncClosedTrades(ExchangeAccount account, ExchangeClient client, ExchangeCredentials credentials) {
        Season season = account.getSeason();
        Instant to = Instant.now().minusSeconds(VOLUME_SYNC_LAG_SECONDS);
        if (season.getEndsAt() != null && to.isAfter(season.getEndsAt())) {
            to = season.getEndsAt();
        }
        Instant from = account.getTradeSyncedAt() == null
            ? season.getStartsAt()
            : account.getTradeSyncedAt().plusMillis(1);
        if (!from.isBefore(to)) {
            return;
        }
        try {
            // Oldest first, so each trade is judged against the minimum take-profit in force at that time.
            List<BigDecimal> pnls = client.fetchClosedPnls(credentials, from, to).stream()
                .sorted(java.util.Comparator.comparingLong(ExchangeClient.ClosedTrade::closedAtMillis))
                .map(ExchangeClient.ClosedTrade::pnl)
                .toList();
            account.recordClosedPnls(pnls, to);
        } catch (ExchangeApiException ex) {
            log.warn("Closed-trade sync failed for account {}: {}", account.getId(), ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(Long accountId) {
        ExchangeAccount account = exchangeAccountRepository.findDetailedById(accountId)
            .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountId));
        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccountByTrader(String traderHandle, Long seasonId) {
        Long resolvedSeasonId = seasonId != null
            ? seasonId
            : seasonService.getActiveSeasonEntity().getId();
        String normalizedHandle = traderHandle.trim().toLowerCase(Locale.ROOT);
        ExchangeAccount account = exchangeAccountRepository
            .findByTraderHandleAndSeasonId(normalizedHandle, resolvedSeasonId)
            .orElseThrow(() -> new ResourceNotFoundException("Account not found for trader: " + normalizedHandle));
        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public List<SnapshotResponse> getSnapshots(Long accountId, int limit) {
        if (!exchangeAccountRepository.existsById(accountId)) {
            throw new ResourceNotFoundException("Account not found: " + accountId);
        }
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return balanceSnapshotRepository
            .findByAccountIdOrderByRecordedAtDesc(accountId, PageRequest.of(0, safeLimit))
            .stream()
            .map(SnapshotResponse::from)
            .toList();
    }

    private void saveSnapshot(ExchangeAccount account) {
        balanceSnapshotRepository.save(new BalanceSnapshot(
            account,
            account.getCurrentEquityUsdt(),
            account.getPnlUsdt(),
            account.getRoiPercent(),
            account.getLastSyncedAt()
        ));
    }

    /**
     * Any account (main or sub) whose total equity is within $45~$300 may join. The real balance is stored as the
     * seed, and the minimum take-profit for win-rate counting is derived from it.
     */
    private void assertStartingEquityInRange(BigDecimal equityUsdt) {
        if (equityUsdt == null
            || equityUsdt.compareTo(MIN_START_EQUITY_USDT) < 0
            || equityUsdt.compareTo(MAX_START_EQUITY_USDT) > 0) {
            throw new BusinessRuleException(
                "총 자산이 $45~$300인 계좌만 등록할 수 있습니다. (메인/서브 계정 모두 가능)"
                    + " 자산이 $300을 초과하면 초과분을 펀딩(Funding) 지갑으로 옮기거나 서브계정을 만들어 등록해 주세요."
            );
        }
    }

    private void validatePassphraseRule(ExchangeType exchange, String apiPassphrase) {
        if (exchange.isPassphraseRequired() && (apiPassphrase == null || apiPassphrase.isBlank())) {
            throw new BusinessRuleException("API passphrase is required for " + exchange);
        }
    }
}
