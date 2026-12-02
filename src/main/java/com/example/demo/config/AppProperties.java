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

    @Getter
    @Setter
    public static class Crypto {
        /** AES master secret; deliberately has no default so a missing AES_SECRET_KEY fails startup. */
        private String secretKey;
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:3000", "https://*.vercel.app");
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
