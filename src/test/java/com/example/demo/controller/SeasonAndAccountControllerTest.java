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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SeasonAndAccountControllerTest {

    private static final String ADMIN_SECRET = "test-admin-secret";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExchangeClientRegistry exchangeClientRegistry;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void activeSeasonIsSeededAndParticipationShowsUpOnTheLeaderboard() throws Exception {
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
        when(mockClient.verifyKeyPermissions(any())).thenReturn(new KeyPermissions(false));

        String signup = mockMvc.perform(post("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\": \"ctrluser\", \"password\": \"pw123456\"}"))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"viewToken\":\"([^\"]+)\"").matcher(signup);
        matcher.find();

        mockMvc.perform(post("/api/v1/participations")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-View-Token", matcher.group(1))
                .content("""
                    {
                      "userId": "ctrluser",
                      "exchange": "BYBIT",
                      "apiKey": "bybit-ctrl-12345678",
                      "apiSecret": "bybit-ctrl-secret",
                      "apiPassphrase": null
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.traderHandle").value("ctrluser"));

        mockMvc.perform(get("/api/v1/leaderboard"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.traderHandle == 'ctrluser')]").exists());
    }

    @Test
    void legacyAccountRegistrationEndpointIsGone() throws Exception {
        // POST /api/v1/accounts was removed: even with the admin secret there is no handler left for it.
        mockMvc.perform(post("/api/v1/accounts")
                .header("X-Admin-Secret", ADMIN_SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"traderHandle\": \"squatter\", \"exchange\": \"BYBIT\", \"apiKey\": \"k\", \"apiSecret\": \"s\"}"))
            .andExpect(status().isNotFound());
    }

    @Test
    void adminEndpointsAreClosedWithoutTheAdminSecret() throws Exception {
        String season = """
            {"code": "HIJACK-1", "name": "Hijack", "initialSeedUsdt": 50,
             "startsAt": "2030-01-01T00:00:00Z", "endsAt": "2030-02-01T00:00:00Z", "active": true}
            """;
        mockMvc.perform(post("/api/v1/seasons").contentType(MediaType.APPLICATION_JSON).content(season))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/seasons").header("X-Admin-Secret", "wrong")
                .contentType(MediaType.APPLICATION_JSON).content(season))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/accounts/1")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/accounts/by-trader/anyone")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/accounts/1/snapshots")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/accounts/1/sync")).andExpect(status().isForbidden());

        // with the secret the guard lets the request through (unknown account -> 404, not 403)
        mockMvc.perform(get("/api/v1/accounts/999999").header("X-Admin-Secret", ADMIN_SECRET))
            .andExpect(status().isNotFound());

        // the active season is untouched and public reads keep working
        mockMvc.perform(get("/api/v1/seasons/active"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("2026-12-S1"));
    }

    @Test
    void registersUserWithOnlyUserIdAndPassword() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "userId": "signupuser",
                      "password": "pw123456"
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.userId").value("signupuser"))
            .andExpect(jsonPath("$.displayName").value("signupuser"))
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void rejectsPasswordsShorterThanEightCharacters() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\": \"shortpw\", \"password\": \"1234567\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors.password").exists());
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

    @Test
    void noCorsHeadersAreSentWhenNoOriginIsConfigured() throws Exception {
        mockMvc.perform(get("/api/v1/seasons/active").header("Origin", "https://evil-app.vercel.app"))
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
