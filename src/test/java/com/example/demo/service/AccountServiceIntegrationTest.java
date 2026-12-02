package com.example.demo.service;

import com.example.demo.model.dto.AccountResponse;
import com.example.demo.model.dto.ParticipationRequest;
import com.example.demo.model.entity.Trader;
import com.example.demo.model.enums.ExchangeType;
import com.example.demo.repository.BalanceSnapshotRepository;
import com.example.demo.repository.ExchangeAccountRepository;
import com.example.demo.repository.TraderRepository;
import com.example.demo.service.exception.BusinessRuleException;
import com.example.demo.service.exception.DuplicateResourceException;
import com.example.demo.service.exception.ForbiddenException;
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

    private String newTrader(String handle) {
        Trader trader = new Trader(handle, handle, "unused-hash");
        String token = trader.issueViewToken();
        traderRepository.save(trader);
        return token;
    }

    private ParticipationRequest request(String handle, ExchangeType exchange, String key, String passphrase) {
        return new ParticipationRequest(handle, exchange, key, "secret-" + key, passphrase);
    }

    @Test
    void enforcesSingleAccountPerTraderAndUniqueApiKey() {
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("60.00"), Instant.now()));
        String sihoToken = newTrader("siho");
        String otherToken = newTrader("other_trader");

        AccountResponse first = accountService.participate(
            request("siho", ExchangeType.BINANCE, "binance-key-11112222", null), sihoToken);
        assertThat(first.initialSeedUsdt()).isEqualByComparingTo("60.0000");
        assertThat(first.maskedApiKey()).isEqualTo("bina****2222");

        // A second participation by the same trader returns the existing account (1인 1계좌)
        AccountResponse again = accountService.participate(
            request("siho", ExchangeType.BYBIT, "bybit-key-33334444", null), sihoToken);
        assertThat(again.accountId()).isEqualTo(first.accountId());

        // The same API key under another trader must fail
        assertThatThrownBy(() -> accountService.participate(
            request("other_trader", ExchangeType.BINANCE, "binance-key-11112222", null), otherToken))
            .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void rejectsParticipationWithoutTheOwnersToken() {
        newTrader("owner");
        assertThatThrownBy(() -> accountService.participate(
            request("owner", ExchangeType.BINANCE, "binance-key-55556666", null), "not-the-token"))
            .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> accountService.participate(
            request("owner", ExchangeType.BINANCE, "binance-key-55556666", null), null))
            .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void okxRequiresPassphrase() {
        String token = newTrader("okxuser");
        assertThatThrownBy(() -> accountService.participate(
            request("okxuser", ExchangeType.OKX, "okx-key-12345678", " "), token))
            .isInstanceOf(BusinessRuleException.class);
    }
}