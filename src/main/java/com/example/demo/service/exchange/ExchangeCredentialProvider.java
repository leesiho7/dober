package com.example.demo.service.exchange;

import com.example.demo.config.AppProperties;
import com.example.demo.model.enums.ExchangeType;
import com.example.demo.service.exception.BusinessRuleException;
import com.example.demo.service.exchange.ExchangeClient.ExchangeCredentials;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
@RequiredArgsConstructor
public class ExchangeCredentialProvider {

    private final AppProperties appProperties;

    public ExchangeType getExchangeType() {
        String configured = appProperties.getExchange().getType();
        if (configured == null || configured.isBlank()) {
            return ExchangeType.BINANCE;
        }
        try {
            return ExchangeType.valueOf(configured.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException("Unsupported exchange type: " + configured);
        }
    }

    public ExchangeCredentials getCredentials() {
        ExchangeType exchange = getExchangeType();
        String apiKey = trimToNull(appProperties.getExchange().getApiKey());
        String apiSecret = trimToNull(appProperties.getExchange().getApiSecret());
        String apiPassphrase = trimToNull(appProperties.getExchange().getApiPassphrase());

        if (apiKey == null || apiSecret == null) {
            throw new BusinessRuleException("Exchange API credentials are not configured");
        }
        if (exchange.isPassphraseRequired() && apiPassphrase == null) {
            throw new BusinessRuleException("API passphrase is required for " + exchange);
        }
        return new ExchangeCredentials(apiKey, apiSecret, apiPassphrase);
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
