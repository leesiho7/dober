package com.example.demo.controller;

import com.example.demo.service.exchange.ExchangeClient;
import com.example.demo.service.exchange.ExchangeClient.ExchangeAccountSnapshot;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SeasonAndAccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExchangeClientRegistry exchangeClientRegistry;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void activeSeasonIsSeededWithFiftyDollarsAndEndpointsWork() throws Exception {
        mockMvc.perform(get("/api/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/seasons/active"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("2026-12-S1"))
            .andExpect(jsonPath("$.initialSeedUsdt").value(50.0));

        ExchangeClient mockClient = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(mockClient);
        when(mockClient.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("55.00"), Instant.now()));

        mockMvc.perform(post("/api/v1/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "traderHandle": "ctrluser",
                      "displayName": "Ctrl User",
                      "exchange": "BYBIT",
                      "apiKey": "bybit-ctrl-12345678",
                      "apiSecret": "bybit-ctrl-secret"
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.traderHandle").value("ctrluser"))
            .andExpect(jsonPath("$.roiPercent").value(10.0));

        mockMvc.perform(get("/api/v1/leaderboard"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].traderHandle").value("ctrluser"))
            .andExpect(jsonPath("$[0].rank").value(1));
    }

    @Test
    void rejectsInvalidAccountPayload() throws Exception {
        mockMvc.perform(post("/api/v1/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "traderHandle": "",
                      "exchange": "BINANCE",
                      "apiKey": "",
                      "apiSecret": ""
                    }
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors.traderHandle").exists());
    }

    @Test
    void registersUserWithOnlyUserIdAndPassword() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "userId": "signupuser",
                      "password": "pw1234"
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.userId").value("signupuser"))
            .andExpect(jsonPath("$.displayName").value("signupuser"))
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void rejectsInvalidUserSignupPayload() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "userId": "",
                      "password": ""
                    }
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors.userId").exists())
            .andExpect(jsonPath("$.fieldErrors.password").exists());
    }
}
