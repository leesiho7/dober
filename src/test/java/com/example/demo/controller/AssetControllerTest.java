package com.example.demo.controller;

import com.example.demo.service.exchange.ExchangeClient;
import com.example.demo.service.exchange.ExchangeClient.AssetHolding;
import com.example.demo.service.exchange.ExchangeClient.AssetOverview;
import com.example.demo.service.exchange.ExchangeClient.ExchangeAccountSnapshot;
import com.example.demo.service.exchange.ExchangeClient.KeyPermissions;
import com.example.demo.service.exchange.ExchangeClient.OpenPosition;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AssetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private ExchangeClientRegistry exchangeClientRegistry;

    private String signUp(String userId) throws Exception {
        String body = mockMvc.perform(post("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\": \"" + userId + "\", \"password\": \"pw123456\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.viewToken").isNotEmpty())
            .andReturn().getResponse().getContentAsString();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"viewToken\":\"([^\"]+)\"").matcher(body);
        if (!matcher.find()) {
            throw new IllegalStateException("viewToken missing in " + body);
        }
        return matcher.group(1);
    }

    @Test
    void assetsAreOnlyVisibleWithTheOwnersToken() throws Exception {
        String token = signUp("assetowner");
        signUp("someoneelse");

        ExchangeClient client = mock(ExchangeClient.class);
        when(exchangeClientRegistry.getClient(any())).thenReturn(client);
        when(client.fetchAccountSnapshot(any()))
            .thenReturn(new ExchangeAccountSnapshot(new BigDecimal("50.00"), Instant.now()));
        when(client.verifyKeyPermissions(any())).thenReturn(new KeyPermissions(false));
        when(client.fetchAssetOverview(any())).thenReturn(new AssetOverview(
            List.of(
                new AssetHolding("USDT", new BigDecimal("30"), new BigDecimal("30")),
                new AssetHolding("BTC", new BigDecimal("0.0003"), new BigDecimal("10"))),
            List.of(new OpenPosition("BTCUSDT", "LONG", new BigDecimal("10"), new BigDecimal("0.005"),
                new BigDecimal("60000"), new BigDecimal("59000"), new BigDecimal("55000"), new BigDecimal("-5"))),
            new BigDecimal("35")));
        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", token)
                .content("{\"userId\": \"assetowner\", \"exchange\": \"BYBIT\", \"apiKey\": \"asset-key-12345678\","
                    + " \"apiSecret\": \"asset-secret-12345678\", \"apiPassphrase\": null}"))
            .andExpect(status().isOk());

        // no token, wrong token, and another user's token are all rejected
        mockMvc.perform(get("/api/v1/assets/assetowner")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/assets/assetowner").header("X-View-Token", "wrong")).andExpect(status().isForbidden());
        String otherToken = signUp("thirduser");
        mockMvc.perform(get("/api/v1/assets/assetowner").header("X-View-Token", otherToken)).andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/assets/assetowner").header("X-View-Token", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalUsd").value(35))
            .andExpect(jsonPath("$.holdings[0].symbol").value("USDT"))
            .andExpect(jsonPath("$.holdings[0].sharePercent").value(75.0))
            .andExpect(jsonPath("$.holdings[1].sharePercent").value(25.0))
            .andExpect(jsonPath("$.positions[0].liquidationPrice").value(55000));
    }

    @Test
    void ownerWithoutLinkedAccountGetsNotFound() throws Exception {
        String token = signUp("noaccount");
        mockMvc.perform(get("/api/v1/assets/noaccount").header("X-View-Token", token))
            .andExpect(status().isNotFound());
    }

    private static String login(String userId, String password) {
        return "{\"userId\": \"" + userId + "\", \"password\": \"" + password + "\"}";
    }

    private String tokenFrom(String body) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"viewToken\":\"([^\"]+)\"").matcher(body);
        if (!matcher.find()) {
            throw new IllegalStateException("viewToken missing in " + body);
        }
        return matcher.group(1);
    }

    @Test
    void loginOnANewDeviceIssuesAFreshTokenAndInvalidatesTheOldOne() throws Exception {
        String firstToken = signUp("deviceuser");

        String body = mockMvc.perform(post("/api/v1/users/login")
                .contentType(MediaType.APPLICATION_JSON).content(login("DeviceUser", "pw123456")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value("deviceuser"))
            .andReturn().getResponse().getContentAsString();
        String secondToken = tokenFrom(body);

        org.assertj.core.api.Assertions.assertThat(secondToken).isNotEqualTo(firstToken);
        // single active token: the first device is locked out, the new one passes the token check (no account yet -> 404)
        mockMvc.perform(get("/api/v1/assets/deviceuser").header("X-View-Token", firstToken)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/assets/deviceuser").header("X-View-Token", secondToken)).andExpect(status().isNotFound());
    }

    @Test
    void wrongPasswordAndUnknownUserGetTheSameUnauthorized() throws Exception {
        signUp("wrongpwuser");
        mockMvc.perform(post("/api/v1/users/login")
                .contentType(MediaType.APPLICATION_JSON).content(login("wrongpwuser", "nope")))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.viewToken").doesNotExist());
        mockMvc.perform(post("/api/v1/users/login")
                .contentType(MediaType.APPLICATION_JSON).content(login("ghostuser", "pw123456")))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void fiveWrongPasswordsLockTheUserEvenForTheCorrectPassword() throws Exception {
        signUp("lockeduser");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/users/login")
                    .contentType(MediaType.APPLICATION_JSON).content(login("lockeduser", "bad" + i)))
                .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/users/login")
                .contentType(MediaType.APPLICATION_JSON).content(login("lockeduser", "pw123456")))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void tokenIsNeverReturnedAgainAfterSignup() throws Exception {
        signUp("tokenonce");
        mockMvc.perform(get("/api/v1/challenge/board/tokenonce"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.viewToken").doesNotExist());
    }
}
