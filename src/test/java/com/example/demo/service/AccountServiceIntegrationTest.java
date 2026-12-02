package com.example.demo.service;

import com.example.demo.model.dto.AccountResponse;
import com.example.demo.model.dto.LeaderboardEntryResponse;
import com.example.demo.model.dto.RegisterAccountRequest;
import com.example.demo.model.enums.ExchangeType;
import com.example.demo.repository.BalanceSnapshotRepository;
import com.example.demo.repository.ExchangeAccountRepository;
import com.example.demo.repository.TraderRepository;
import com.example.demo.service.exception.BusinessRuleException;
import com.example.demo.service.exception.DuplicateResourceException;
import com.example.demo.service.exchange.ExchangeClient;
import com.example.demo.service.exchange.ExchangeClient.ExchangeAccountSnapshot;
import com.example.demo.service.exchange.ExchangeClientRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
class AccountServiceIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private LeaderboardService leaderboardService;

    @Autowired
    private SeasonService seasonService;

    @Autowired
    private BalanceSnapshotRepository balanceSnapshotRepository;

    @Autowired
    private ExchangeAccountRepository exchangeAccountRepository;

    @Autowired
    private TraderRepository traderRepository;

    @MockitoBean
    private ExchangeClientRegistry exchangeClientRegistry;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    private ExchangeClient mockClient;

    @BeforeEach
    void setUp() {
        balanceSnapshotRepository.deleteAll();
        exchangeAccountRepository.deleteAll();
        traderRepository.deleteAll();

        mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
    }

    @Test
    void enforcesSingleAccountPerTraderAndRanksByRoi() {
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("60.00"), Instant.now()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("80.00"), Instant.now()));

        AccountResponse first = accountService.registerAccount(new RegisterAccountRequest(
            "siho",
            "Siho",
            ExchangeType.BINANCE,
            "binance-key-11112222",
            "binance-secret",
            null,
            null
        ));

        assertThat(first.initialSeedUsdt()).isEqualByComparingTo("50.0000");
        assertThat(first.roiPercent()).isEqualByComparingTo("20.0000");
        assertThat(first.maskedApiKey()).isEqualTo("bina****2222");

        // Second account for same trader in Season 1 must fail (1인 1계좌)
        assertThatThrownBy(() -> accountService.registerAccount(new RegisterAccountRequest(
            "siho",
            "Siho",
            ExchangeType.BYBIT,
            "bybit-key-33334444",
            "bybit-secret",
            null,
            null
        ))).isInstanceOf(DuplicateResourceException.class);

        // Same API key under another trader must fail
        assertThatThrownBy(() -> accountService.registerAccount(new RegisterAccountRequest(
            "other_trader",
            "Other",
            ExchangeType.BINANCE,
            "binance-key-11112222",
            "binance-secret",
            null,
            null
        ))).isInstanceOf(DuplicateResourceException.class);

        // Second trader with OKX ranks #1 (60% ROI > 20% ROI)
        AccountResponse second = accountService.registerAccount(new RegisterAccountRequest(
            "alex",
            "Alex",
            ExchangeType.OKX,
            "okx-key-99998888",
            "okx-secret",
            "okx-passphrase",
            null
        ));
        assertThat(second.roiPercent()).isEqualByComparingTo("60.0000");

        Long seasonId = seasonService.getActiveSeason().id();
        List<LeaderboardEntryResponse> leaderboard = leaderboardService.getLeaderboard(seasonId, 10);
        assertThat(leaderboard).hasSize(2);
        assertThat(leaderboard.get(0).traderHandle()).isEqualTo("alex");
        assertThat(leaderboard.get(0).rank()).isEqualTo(1);
        assertThat(leaderboard.get(1).traderHandle()).isEqualTo("siho");
        assertThat(leaderboard.get(1).rank()).isEqualTo(2);
    }

    @Test
    void okxRequiresPassphrase() {
        assertThatThrownBy(() -> accountService.registerAccount(new RegisterAccountRequest(
            "okxuser",
            "OkxUser",
            ExchangeType.OKX,
            "okx-key-12345678",
            "okx-secret",
            " ",
            null
        ))).isInstanceOf(BusinessRuleException.class);
    }
}
