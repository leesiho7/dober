package com.example.demo.controller;

import com.example.demo.service.exception.BusinessRuleException;
import com.example.demo.service.exchange.ExchangeClient;
import com.example.demo.service.exchange.ExchangeClient.ExchangeAccountSnapshot;
import com.example.demo.service.exchange.ExchangeClient.KeyPermissions;
import com.example.demo.service.exchange.ExchangeClientRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ParticipationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private ExchangeClientRegistry exchangeClientRegistry;

    @Test
    void participatesWithUserSuppliedKeyAndUsesJoinEquityAsSeed() throws Exception {
        ExchangeClient mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("52.00"), Instant.now()));

        createUser("participant");

        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("participant")).content(participation("participant", "BINANCE", "user-key-12345678", null)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.traderHandle").value("participant"))
            .andExpect(jsonPath("$.initialSeedUsdt").value(52.0))
            .andExpect(jsonPath("$.currentEquityUsdt").value(52.0))
            .andExpect(jsonPath("$.roiPercent").value(0.0));
    }

    @Test
    void rejectsKeyWithWithdrawPermission() throws Exception {
        ExchangeClient mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("50.00"), Instant.now()));
        when(mockClient.verifyKeyPermissions(any()))
            .thenThrow(new BusinessRuleException("Withdraw permission must be disabled on the API key"));

        createUser("withdrawer");

        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("withdrawer")).content(participation("withdrawer", "BYBIT", "withdraw-key-12345678", null)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAccountOutsideFairSeedRange() throws Exception {
        ExchangeClient mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("300.01"), Instant.now()));

        createUser("whale");

        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("whale")).content(participation("whale", "BINANCE", "whale-key-12345678", null)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("총 자산이 $45~$300인 계좌만 등록할 수 있습니다.")));

        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("44.99"), Instant.now()));
        createUser("minnow");
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("minnow")).content(participation("minnow", "BINANCE", "minnow-key-12345678", null)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void acceptsMainAccountEquityUpTo300AndStoresMinTakeProfit() throws Exception {
        ExchangeClient mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("300.00"), Instant.now()));

        createUser("bigmain");

        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("bigmain")).content(participation("bigmain", "BYBIT", "main-key-12345678", null)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.initialSeedUsdt").value(300.0));
    }

    @Test
    void acceptsRangeEdgeAndStoresRealBalanceAsSeed() throws Exception {
        ExchangeClient mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("49.10"), Instant.now()));

        createUser("feepayer");

        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("feepayer")).content(participation("feepayer", "BYBIT", "fee-key-12345678", null)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.initialSeedUsdt").value(49.1))
            .andExpect(jsonPath("$.roiPercent").value(0.0));
    }

    @Test
    void storesCanTradeFlagFromKeyPermissions() throws Exception {
        ExchangeClient mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("50.00"), Instant.now()));
        when(mockClient.verifyKeyPermissions(any())).thenReturn(new KeyPermissions(true));

        createUser("rwtrader");
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("rwtrader")).content(participation("rwtrader", "BYBIT", "rw-key-12345678", null)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.canTrade").value(true));

        when(mockClient.verifyKeyPermissions(any())).thenReturn(new KeyPermissions(false));
        createUser("rotrader");
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("rotrader")).content(participation("rotrader", "BYBIT", "ro-key-12345678", null)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.canTrade").value(false));
    }

    @Test
    void participationRequiresTheOwnersViewToken() throws Exception {
        ExchangeClient mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("50.00"), Instant.now()));

        createUser("victim");
        createUser("attacker");

        // no token, a made-up token, and another user's token must all be rejected
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(participation("victim", "BYBIT", "squat-key-12345678", null)))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", "made-up")
                .content(participation("victim", "BYBIT", "squat-key-12345678", null)))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("attacker"))
                .content(participation("victim", "BYBIT", "squat-key-12345678", null)))
            .andExpect(status().isForbidden());

        // the owner still can
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("victim"))
                .content(participation("victim", "BYBIT", "owner-key-12345678", null)))
            .andExpect(status().isOk());
    }

    @Test
    void okxRequiresPassphrase() throws Exception {
        createUser("okxer");

        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", tokenOf("okxer")).content(participation("okxer", "OKX", "okx-key-12345678", null)))
            .andExpect(status().isBadRequest());
    }

    private final java.util.Map<String, String> tokens = new java.util.HashMap<>();

    private String tokenOf(String userId) {
        return tokens.get(userId);
    }

    private void createUser(String userId) throws Exception {
        String body = mockMvc.perform(post("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "userId": "%s",
                      "password": "pw123456"
                    }
                    """.formatted(userId)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"viewToken\":\"([^\"]+)\"").matcher(body);
        if (!matcher.find()) {
            throw new IllegalStateException("viewToken missing in " + body);
        }
        tokens.put(userId, matcher.group(1));
    }

    private String participation(String userId, String exchange, String apiKey, String passphrase) {
        return """
            {
              "userId": "%s",
              "exchange": "%s",
              "apiKey": "%s",
              "apiSecret": "user-secret-12345678",
              "apiPassphrase": %s
            }
            """.formatted(userId, exchange, apiKey, passphrase == null ? "null" : "\"" + passphrase + "\"");
    }
}
