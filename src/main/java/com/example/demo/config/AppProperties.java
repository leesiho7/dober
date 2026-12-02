package com.example.demo.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Crypto crypto = new Crypto();
    private Cors cors = new Cors();
    private SeasonDefaults season = new SeasonDefaults();
    private Sync sync = new Sync();
    private Exchange exchange = new Exchange();
    private Admin admin = new Admin();
    private Proxy proxy = new Proxy();
    private RateLimit rateLimit = new RateLimit();

    @Getter
    @Setter
    public static class Crypto {
        /** AES master secret; deliberately has no default so a missing AES_SECRET_KEY fails startup. */
        private String secretKey;
    }

    @Getter
    @Setter
    public static class Cors {
        /** Exact origins (or patterns) from CORS_ALLOWED_ORIGINS; empty = no cross-origin browser access at all. */
        private List<String> allowedOrigins = List.of();
    }

    @Getter
    @Setter
    public static class Admin {
        /** Value of the X-Admin-Secret header that unlocks admin endpoints; blank = admin endpoints are disabled. */
        private String secretKey = "";
    }

    @Getter
    @Setter
    public static class Proxy {
        /**
         * Secret shared with the Next.js proxy routes (PROXY_SHARED_SECRET). Only requests carrying it may supply
         * the real visitor IP in X-Client-IP; without it the backend sees only the proxy's IP.
         */
        private String sharedSecret = "";
    }

    @Getter
    @Setter
    public static class RateLimit {
        private int windowSeconds = 600;
        private int signupMax = 20;
        private int loginMax = 20;
        private int participateMax = 10;
    }

    @Getter
    @Setter
    public static class SeasonDefaults {
        private String defaultName = "2026-12 Season 1";
        private BigDecimal defaultSeedUsdt = new BigDecimal("50.00");
    }

    @Getter
    @Setter
    public static class Sync {
        private boolean enabled = true;
        private long fixedDelayMs = 60000L;
    }

    @Getter
    @Setter
    public static class Exchange {
        private String type = "BINANCE";
        private String apiKey = "";
        private String apiSecret = "";
        private String apiPassphrase = "";
        private String binanceBaseUrl = "https://fapi.binance.com";
        /** Spot/SAPI host, used only to read API key restrictions (withdraw permission). */
        private String binanceSpotBaseUrl = "https://api.binance.com";
        private String bybitBaseUrl = "https://api.bybit.com";
        private String okxBaseUrl = "https://www.okx.com";
    }
}
