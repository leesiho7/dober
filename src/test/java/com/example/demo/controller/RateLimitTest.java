package com.example.demo.controller;

import com.example.demo.service.exchange.ExchangeClientRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "app.rate-limit.login-max=3",
    "app.rate-limit.window-seconds=600",
    "app.proxy.shared-secret=proxy-secret-for-test"
})
@AutoConfigureMockMvc
class RateLimitTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private ExchangeClientRegistry exchangeClientRegistry;

    private final java.util.concurrent.atomic.AtomicInteger sequence = new java.util.concurrent.atomic.AtomicInteger();

    /** A different unknown user id each time, so the per-user password lockout never interferes with the IP limit. */
    private MockHttpServletRequestBuilder login() {
        return post("/api/v1/users/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"userId\": \"ghost" + sequence.incrementAndGet() + "\", \"password\": \"whatever1\"}");
    }

    @Test
    void fourthLoginFromTheSameIpWithinTheWindowIsRejected() throws Exception {
        String ip = "203.0.113.10";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(login().header("X-Forwarded-For", ip)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login().header("X-Forwarded-For", ip))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"));
    }

    @Test
    void anotherIpHasItsOwnBucket() throws Exception {
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(login().header("X-Forwarded-For", "203.0.113.20"));
        }
        mockMvc.perform(login().header("X-Forwarded-For", "203.0.113.20")).andExpect(status().isTooManyRequests());
        mockMvc.perform(login().header("X-Forwarded-For", "203.0.113.21")).andExpect(status().isUnauthorized());
    }

    @Test
    void spoofedLeftmostForwardedForEntryDoesNotEscapeTheLimit() throws Exception {
        // the platform edge appends the real peer last; whatever the client puts in front is ignored
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(login().header("X-Forwarded-For", "1.1." + i + ".1, 198.51.100.7"))
                .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login().header("X-Forwarded-For", "9.9.9.9, 198.51.100.7"))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void clientIpHeaderIsOnlyTrustedWithTheProxySecret() throws Exception {
        // without the secret X-Client-IP is ignored: every request shares the socket-address bucket
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(login().header("X-Client-IP", "10.1.0." + i)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login().header("X-Client-IP", "10.1.0.99")).andExpect(status().isTooManyRequests());

        // with the secret each visitor IP forwarded by the proxy gets its own bucket
        mockMvc.perform(login().header("X-Proxy-Secret", "proxy-secret-for-test").header("X-Client-IP", "10.2.0.1"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(login().header("X-Proxy-Secret", "proxy-secret-for-test").header("X-Client-IP", "10.2.0.2"))
            .andExpect(status().isUnauthorized());
        // a wrong secret falls back to the shared bucket, which is already exhausted
        mockMvc.perform(login().header("X-Proxy-Secret", "wrong").header("X-Client-IP", "10.2.0.3"))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void readEndpointsAreNotRateLimited() throws Exception {
        for (int i = 0; i < 30; i++) {
            mockMvc.perform(get("/api/v1/seasons/active")).andExpect(status().isOk());
        }
    }
}
