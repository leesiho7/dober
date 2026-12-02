package com.example.demo.controller;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ChallengeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private ExchangeClientRegistry exchangeClientRegistry;

    @Test
    void unknownUserIsNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/challenge/board/nobody"))
            .andExpect(status().isNotFound());
    }

    @Test
    void boardGrowsFromSignupToLinkedAccount() throws Exception {
        String signup = mockMvc.perform(post("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\": \"boarduser\", \"password\": \"pw123456\"}"))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        java.util.regex.Matcher tokenMatcher = java.util.regex.Pattern.compile("\"viewToken\":\"([^\"]+)\"").matcher(signup);
        tokenMatcher.find();
        String token = tokenMatcher.group(1);

        mockMvc.perform(get("/api/v1/challenge/board/boarduser"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value("boarduser"))
            .andExpect(jsonPath("$.totalCells").value(391))
            .andExpect(jsonPath("$.completedCount").value(0))
            .andExpect(jsonPath("$.targets.length()").value(391))
            .andExpect(jsonPath("$.tierFloorUsd").doesNotExist());

        ExchangeClient client = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(client);
        when(client.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("50.00"), Instant.now()));
        when(client.verifyKeyPermissions(any())).thenReturn(new KeyPermissions(false));
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", token)
                .content("{\"userId\": \"boarduser\", \"exchange\": \"BYBIT\", \"apiKey\": \"board-key-12345678\","
                    + " \"apiSecret\": \"board-secret-12345678\", \"apiPassphrase\": null}"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/challenge/board/boarduser"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.completedCount").value(0))
            .andExpect(jsonPath("$.tierFloorUsd").value(1.0))
            .andExpect(jsonPath("$.targets.length()").value(391));
    }
}
